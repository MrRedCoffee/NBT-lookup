import net.querz.nbt.io.NBTUtil;
import net.querz.nbt.io.NamedTag;
import net.querz.nbt.io.NBTInputStream;
import net.querz.nbt.tag.*;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.InflaterInputStream;

/**
 * Minecraft Entity Logger Tool
 * Logs all data from every entity in a Minecraft world.
 * 
 * Build with Maven:
 *   mvn clean compile exec:java
 * 
 * Or compile manually:
 *   javac -cp "nbt-6.1.jar" LogEntities.java
 *   java -cp ".;nbt-6.1.jar" LogEntities
 */
public class LogEntities {
    
    // =============================================================================
    // CONFIGURATION
    // =============================================================================
    
    private static final String WORLD_PATH = "C:\\Users\\Arthur\\Documents\\mine-server\\world";
    private static final String OUTPUT_FILE = "entity_log.txt";
    private static final boolean VERBOSE_OUTPUT = true; // Print to console as well as file
    // Optional: set to a specific entity id (e.g., "minecraft:armor_stand") to log only that type.
    // Leave null or blank to log all entity types.
    private static final String ONLY_ENTITY_ID = "minecraft:armor_stand";
    
    // Number of threads for parallel processing
    private static final int THREAD_COUNT = Runtime.getRuntime().availableProcessors();
    
    // Statistics
    private static final AtomicInteger filesProcessed = new AtomicInteger(0);
    private static final AtomicInteger entitiesLogged = new AtomicInteger(0);
    private static final AtomicInteger blockEntitiesLogged = new AtomicInteger(0);
    private static final Object LOG_LOCK = new Object();
    private static BufferedWriter logWriter;
    
    private static final int SECTOR_SIZE = 4096;
    
    // =============================================================================
    // MAIN
    // =============================================================================
    
    public static void main(String[] args) {
        System.out.println("=".repeat(60));
        System.out.println("MINECRAFT ENTITY LOGGER TOOL (Java)");
        System.out.println("=".repeat(60));
        System.out.printf("World Path: %s%n", WORLD_PATH);
        System.out.printf("Output File: %s%n", OUTPUT_FILE);
        System.out.printf("Threads: %d%n", THREAD_COUNT);
        System.out.println("=".repeat(60));
        System.out.println();
        
        Path worldPath = Paths.get(WORLD_PATH);
        if (!Files.exists(worldPath)) {
            System.err.println("[ERROR] World path does not exist: " + worldPath);
            return;
        }
        
        try {
            logWriter = Files.newBufferedWriter(Paths.get(OUTPUT_FILE));
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to open log file: " + e.getMessage());
            return;
        }

        // Add header to log
        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        writeLogLine("=".repeat(80));
        writeLogLine("MINECRAFT ENTITY LOG");
        writeLogLine("Generated: " + timestamp);
        writeLogLine("World: " + WORLD_PATH);
        writeLogLine("=".repeat(80));
        writeLogLine("");
        
        long startTime = System.currentTimeMillis();
        
        // Process entity region files (entities folder - MC 1.17+)
        System.out.println("[INFO] Processing entity region files (entities folder)...");
        processEntityRegions(worldPath);
        
        // Process region files (block entities and legacy entities)
        System.out.println("[INFO] Processing region files (block entities & legacy entities)...");
        processAllRegions(worldPath);
        
        // Process player data
        System.out.println("[INFO] Processing player data files...");
        processAllPlayers(worldPath);
        
        long elapsed = System.currentTimeMillis() - startTime;
        
        // Add summary to log
        writeLogLine("");
        writeLogLine("=".repeat(80));
        writeLogLine("SUMMARY");
        writeLogLine("=".repeat(80));
        writeLogLine(String.format("Files processed: %d", filesProcessed.get()));
        writeLogLine(String.format("Entities logged: %d", entitiesLogged.get()));
        writeLogLine(String.format("Block entities logged: %d", blockEntitiesLogged.get()));
        writeLogLine(String.format("Time elapsed: %.2f seconds", elapsed / 1000.0));

        try {
            closeLogWriter();
            System.out.println();
            System.out.println("[INFO] Log written to: " + OUTPUT_FILE);
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to close log file: " + e.getMessage());
        }
        
        // Summary
        System.out.println();
        System.out.println("=".repeat(60));
        System.out.println("SUMMARY");
        System.out.println("=".repeat(60));
        System.out.printf("Files processed: %d%n", filesProcessed.get());
        System.out.printf("Entities logged: %d%n", entitiesLogged.get());
        System.out.printf("Block entities logged: %d%n", blockEntitiesLogged.get());
        System.out.printf("Time elapsed: %.2f seconds%n", elapsed / 1000.0);
        System.out.println("=".repeat(60));
    }
    
    // =============================================================================
    // ENTITY LOGGING
    // =============================================================================
    
    private static void logEntity(CompoundTag entity, String context) {
        if (entity == null) return;
        
        StringBuilder sb = new StringBuilder();
        sb.append("-".repeat(60)).append("\n");
        sb.append("Context: ").append(context).append("\n");
        
        // Get entity ID
        String entityId = getStringTag(entity, "id");
        if (!shouldLogEntityId(entityId)) return;
        if (entityId != null) {
            sb.append("Entity ID: ").append(entityId).append("\n");
        }
        
        // Get position
        ListTag<?> pos = entity.getListTag("Pos");
        if (pos != null && pos.size() >= 3) {
            sb.append(String.format("Position: [%.2f, %.2f, %.2f]%n",
                getDoubleFromList(pos, 0),
                getDoubleFromList(pos, 1),
                getDoubleFromList(pos, 2)));
        }
        
        // Get UUID
        if (entity.containsKey("UUID")) {
            int[] uuid = entity.getIntArray("UUID");
            if (uuid != null && uuid.length == 4) {
                sb.append(String.format("UUID: %08x-%04x-%04x-%04x-%012x%n",
                    uuid[0], (uuid[1] >> 16) & 0xFFFF, uuid[1] & 0xFFFF,
                    (uuid[2] >> 16) & 0xFFFF, ((long)(uuid[2] & 0xFFFF) << 32) | (uuid[3] & 0xFFFFFFFFL)));
            }
        }
        
        // Get custom name if present
        String customName = getStringTag(entity, "CustomName");
        if (customName != null) {
            sb.append("Custom Name: ").append(customName).append("\n");
        }
        
        // Log full NBT data
        sb.append("Full NBT Data:\n");
        sb.append(formatNBT(entity, 1));
        sb.append("\n");
        
        String logEntry = sb.toString();
        writeLogEntry(logEntry);
        
        if (VERBOSE_OUTPUT) {
            System.out.println(logEntry);
        }
        
        entitiesLogged.incrementAndGet();
    }
    
    private static void logBlockEntity(CompoundTag blockEntity, String context) {
        if (blockEntity == null) return;
        
        StringBuilder sb = new StringBuilder();
        sb.append("-".repeat(60)).append("\n");
        sb.append("Context: ").append(context).append("\n");
        sb.append("Type: BLOCK ENTITY\n");
        
        // Get block entity ID
        String beId = getStringTag(blockEntity, "id");
        if (!shouldLogEntityId(beId)) return;
        if (beId != null) {
            sb.append("Block Entity ID: ").append(beId).append("\n");
        }
        
        // Get position
        int x = blockEntity.getInt("x");
        int y = blockEntity.getInt("y");
        int z = blockEntity.getInt("z");
        sb.append(String.format("Position: [%d, %d, %d]%n", x, y, z));
        
        // Get custom name if present
        String customName = getStringTag(blockEntity, "CustomName");
        if (customName != null) {
            sb.append("Custom Name: ").append(customName).append("\n");
        }
        
        // Log full NBT data
        sb.append("Full NBT Data:\n");
        sb.append(formatNBT(blockEntity, 1));
        sb.append("\n");
        
        String logEntry = sb.toString();
        writeLogEntry(logEntry);
        
        if (VERBOSE_OUTPUT) {
            System.out.println(logEntry);
        }
        
        blockEntitiesLogged.incrementAndGet();
    }
    
    // =============================================================================
    // NBT FORMATTING
    // =============================================================================
    
    private static String formatNBT(Tag<?> tag, int indent) {
        String prefix = "  ".repeat(indent);
        StringBuilder sb = new StringBuilder();
        
        if (tag instanceof CompoundTag) {
            CompoundTag compound = (CompoundTag) tag;
            sb.append("{\n");
            for (String key : compound.keySet()) {
                Tag<?> child = compound.get(key);
                sb.append(prefix).append("  ").append(key).append(": ");
                sb.append(formatNBT(child, indent + 1));
                sb.append("\n");
            }
            sb.append(prefix).append("}");
        } else if (tag instanceof ListTag) {
            ListTag<?> list = (ListTag<?>) tag;
            if (list.size() == 0) {
                sb.append("[]");
            } else {
                sb.append("[\n");
                for (int i = 0; i < list.size(); i++) {
                    sb.append(prefix).append("  [").append(i).append("]: ");
                    sb.append(formatNBT(list.get(i), indent + 1));
                    sb.append("\n");
                }
                sb.append(prefix).append("]");
            }
        } else if (tag instanceof StringTag) {
            sb.append("\"").append(((StringTag) tag).getValue()).append("\"");
        } else if (tag instanceof IntArrayTag) {
            int[] arr = ((IntArrayTag) tag).getValue();
            sb.append(Arrays.toString(arr));
        } else if (tag instanceof ByteArrayTag) {
            byte[] arr = ((ByteArrayTag) tag).getValue();
            sb.append("[").append(arr.length).append(" bytes]");
        } else if (tag instanceof LongArrayTag) {
            long[] arr = ((LongArrayTag) tag).getValue();
            sb.append(Arrays.toString(arr));
        } else {
            sb.append(tag.toString());
        }
        
        return sb.toString();
    }
    
    private static String getStringTag(CompoundTag compound, String key) {
        StringTag tag = compound.getStringTag(key);
        return tag != null ? tag.getValue() : null;
    }
    
    private static double getDoubleFromList(ListTag<?> list, int index) {
        Tag<?> tag = list.get(index);
        if (tag instanceof DoubleTag) {
            return ((DoubleTag) tag).asDouble();
        } else if (tag instanceof FloatTag) {
            return ((FloatTag) tag).asFloat();
        }
        return 0.0;
    }
    
    // =============================================================================
    // ENTITY REGION FILE PROCESSING (MC 1.17+)
    // =============================================================================
    
    private static void processEntityRegions(Path worldPath) {
        Path entitiesDir = worldPath.resolve("entities");
        if (!Files.exists(entitiesDir)) {
            System.out.println("[INFO] No entities folder found (pre-1.17 world or no entity files)");
            return;
        }
        
        List<File> mcaFiles;
        try (Stream<Path> stream = Files.list(entitiesDir)) {
            mcaFiles = stream
                .filter(p -> p.toString().endsWith(".mca"))
                .map(Path::toFile)
                .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to list entity files: " + e.getMessage());
            return;
        }
        
        int totalFiles = mcaFiles.size();
        System.out.printf("[INFO] Found %d entity region files to process%n", totalFiles);
        
        AtomicInteger processed = new AtomicInteger(0);
        
        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Future<?>> futures = new ArrayList<>();
        
        for (File mcaFile : mcaFiles) {
            futures.add(executor.submit(() -> {
                processEntityRegionFile(mcaFile);
                int current = processed.incrementAndGet();
                filesProcessed.incrementAndGet();
                printProgress("Entities", current, totalFiles, mcaFile.getName());
            }));
        }
        
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException | ExecutionException e) {
                System.err.println("[ERROR] Task failed: " + e.getMessage());
            }
        }
        
        executor.shutdown();
        System.out.println();
    }
    
    private static void processEntityRegionFile(File regionFile) {
        try {
            byte[] fileData = Files.readAllBytes(regionFile.toPath());
            if (fileData.length < 8192) return;
            
            for (int chunkIndex = 0; chunkIndex < 1024; chunkIndex++) {
                int headerOffset = chunkIndex * 4;
                int locationData = ((fileData[headerOffset] & 0xFF) << 16) |
                                   ((fileData[headerOffset + 1] & 0xFF) << 8) |
                                   (fileData[headerOffset + 2] & 0xFF);
                int sectorCount = fileData[headerOffset + 3] & 0xFF;
                
                if (locationData == 0 || sectorCount == 0) continue;
                
                int chunkOffset = locationData * SECTOR_SIZE;
                if (chunkOffset + 5 > fileData.length) continue;
                
                int chunkLength = ((fileData[chunkOffset] & 0xFF) << 24) |
                                  ((fileData[chunkOffset + 1] & 0xFF) << 16) |
                                  ((fileData[chunkOffset + 2] & 0xFF) << 8) |
                                  (fileData[chunkOffset + 3] & 0xFF);
                int compressionType = fileData[chunkOffset + 4] & 0xFF;
                
                if (chunkLength <= 1 || chunkOffset + 4 + chunkLength > fileData.length) continue;
                if (compressionType != 2) continue;
                
                byte[] compressedData = Arrays.copyOfRange(fileData, chunkOffset + 5, chunkOffset + 4 + chunkLength);
                CompoundTag chunkData;
                try (ByteArrayInputStream bais = new ByteArrayInputStream(compressedData);
                     InflaterInputStream inflater = new InflaterInputStream(bais);
                     NBTInputStream nbtIn = new NBTInputStream(inflater)) {
                    NamedTag namedTag = nbtIn.readTag(Tag.DEFAULT_MAX_DEPTH);
                    if (!(namedTag.getTag() instanceof CompoundTag)) continue;
                    chunkData = (CompoundTag) namedTag.getTag();
                } catch (Exception e) {
                    continue;
                }
                
                // Get entities from entity region file
                @SuppressWarnings("unchecked")
                ListTag<CompoundTag> entities = (ListTag<CompoundTag>) chunkData.getListTag("Entities");
                if (entities != null) {
                    String context = String.format("Entity Region: %s | Chunk %d", regionFile.getName(), chunkIndex);
                    for (CompoundTag entity : entities) {
                        logEntity(entity, context);
                    }
                }
            }
        } catch (IOException e) {
            System.err.printf("[ERROR] Failed to process %s: %s%n", regionFile.getName(), e.getMessage());
        }
    }
    
    // =============================================================================
    // REGION FILE PROCESSING (Block Entities + Legacy Entities)
    // =============================================================================
    
    private static void processAllRegions(Path worldPath) {
        Path regionDir = worldPath.resolve("region");
        if (!Files.exists(regionDir)) {
            System.err.println("[ERROR] Region directory not found: " + regionDir);
            return;
        }
        
        List<File> mcaFiles;
        try (Stream<Path> stream = Files.list(regionDir)) {
            mcaFiles = stream
                .filter(p -> p.toString().endsWith(".mca"))
                .map(Path::toFile)
                .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to list region files: " + e.getMessage());
            return;
        }
        
        int totalFiles = mcaFiles.size();
        System.out.printf("[INFO] Found %d region files to process%n", totalFiles);
        
        AtomicInteger processed = new AtomicInteger(0);
        
        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Future<?>> futures = new ArrayList<>();
        
        for (File mcaFile : mcaFiles) {
            futures.add(executor.submit(() -> {
                processRegionFile(mcaFile);
                int current = processed.incrementAndGet();
                filesProcessed.incrementAndGet();
                printProgress("Regions", current, totalFiles, mcaFile.getName());
            }));
        }
        
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException | ExecutionException e) {
                System.err.println("[ERROR] Task failed: " + e.getMessage());
            }
        }
        
        executor.shutdown();
        System.out.println();
    }
    
    private static void processRegionFile(File regionFile) {
        try {
            byte[] fileData = Files.readAllBytes(regionFile.toPath());
            if (fileData.length < 8192) return;
            
            for (int chunkIndex = 0; chunkIndex < 1024; chunkIndex++) {
                int headerOffset = chunkIndex * 4;
                int locationData = ((fileData[headerOffset] & 0xFF) << 16) |
                                   ((fileData[headerOffset + 1] & 0xFF) << 8) |
                                   (fileData[headerOffset + 2] & 0xFF);
                int sectorCount = fileData[headerOffset + 3] & 0xFF;
                
                if (locationData == 0 || sectorCount == 0) continue;
                
                int chunkOffset = locationData * SECTOR_SIZE;
                if (chunkOffset + 5 > fileData.length) continue;
                
                int chunkLength = ((fileData[chunkOffset] & 0xFF) << 24) |
                                  ((fileData[chunkOffset + 1] & 0xFF) << 16) |
                                  ((fileData[chunkOffset + 2] & 0xFF) << 8) |
                                  (fileData[chunkOffset + 3] & 0xFF);
                int compressionType = fileData[chunkOffset + 4] & 0xFF;
                
                if (chunkLength <= 1 || chunkOffset + 4 + chunkLength > fileData.length) continue;
                if (compressionType != 2) continue;
                
                byte[] compressedData = Arrays.copyOfRange(fileData, chunkOffset + 5, chunkOffset + 4 + chunkLength);
                CompoundTag chunkData;
                try (ByteArrayInputStream bais = new ByteArrayInputStream(compressedData);
                     InflaterInputStream inflater = new InflaterInputStream(bais);
                     NBTInputStream nbtIn = new NBTInputStream(inflater)) {
                    NamedTag namedTag = nbtIn.readTag(Tag.DEFAULT_MAX_DEPTH);
                    if (!(namedTag.getTag() instanceof CompoundTag)) continue;
                    chunkData = (CompoundTag) namedTag.getTag();
                } catch (Exception e) {
                    continue;
                }
                
                String baseContext = String.format("Region: %s | Chunk %d", regionFile.getName(), chunkIndex);
                
                // Process block entities (1.18+ format)
                @SuppressWarnings("unchecked")
                ListTag<CompoundTag> blockEntities = (ListTag<CompoundTag>) chunkData.getListTag("block_entities");
                if (blockEntities != null) {
                    for (CompoundTag blockEntity : blockEntities) {
                        logBlockEntity(blockEntity, baseContext);
                    }
                }
                
                // Process legacy block entities (pre-1.18)
                CompoundTag level = chunkData.getCompoundTag("Level");
                if (level != null) {
                    @SuppressWarnings("unchecked")
                    ListTag<CompoundTag> legacyBE = (ListTag<CompoundTag>) level.getListTag("TileEntities");
                    if (legacyBE != null) {
                        for (CompoundTag blockEntity : legacyBE) {
                            logBlockEntity(blockEntity, baseContext + " (Legacy)");
                        }
                    }
                    
                    // Process legacy entities (pre-1.17, entities stored in region files)
                    @SuppressWarnings("unchecked")
                    ListTag<CompoundTag> legacyEntities = (ListTag<CompoundTag>) level.getListTag("Entities");
                    if (legacyEntities != null) {
                        for (CompoundTag entity : legacyEntities) {
                            logEntity(entity, baseContext + " (Legacy Entities)");
                        }
                    }
                }
            }
        } catch (IOException e) {
            System.err.printf("[ERROR] Failed to process %s: %s%n", regionFile.getName(), e.getMessage());
        }
    }
    
    // =============================================================================
    // PLAYER DATA PROCESSING
    // =============================================================================
    
    private static void processAllPlayers(Path worldPath) {
        Path playerDataDir = worldPath.resolve("playerdata");
        if (!Files.exists(playerDataDir)) {
            System.err.println("[ERROR] Playerdata directory not found: " + playerDataDir);
            return;
        }
        
        List<File> datFiles;
        try (Stream<Path> stream = Files.list(playerDataDir)) {
            datFiles = stream
                .filter(p -> p.toString().endsWith(".dat"))
                .map(Path::toFile)
                .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to list player files: " + e.getMessage());
            return;
        }
        
        int totalFiles = datFiles.size();
        System.out.printf("[INFO] Found %d player data files to process%n", totalFiles);
        
        AtomicInteger processed = new AtomicInteger(0);
        
        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Future<?>> futures = new ArrayList<>();
        
        for (File datFile : datFiles) {
            futures.add(executor.submit(() -> {
                processPlayerFile(datFile);
                int current = processed.incrementAndGet();
                filesProcessed.incrementAndGet();
                String shortUuid = datFile.getName().substring(0, Math.min(8, datFile.getName().length())) + "...";
                printProgress("Players", current, totalFiles, shortUuid);
            }));
        }
        
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException | ExecutionException e) {
                System.err.println("[ERROR] Task failed: " + e.getMessage());
            }
        }
        
        executor.shutdown();
        System.out.println();
    }
    
    private static void processPlayerFile(File playerFile) {
        String playerUuid = playerFile.getName().replace(".dat", "");
        
        try {
            NamedTag namedTag = NBTUtil.read(playerFile);
            if (!(namedTag.getTag() instanceof CompoundTag)) return;
            
            CompoundTag playerData = (CompoundTag) namedTag.getTag();
            
            // Log player as an entity (players are entities too!)
            String context = "Player: " + playerUuid;
            if (!shouldLogEntityId("minecraft:player")) return;
            
            StringBuilder sb = new StringBuilder();
            sb.append("-".repeat(60)).append("\n");
            sb.append("Context: ").append(context).append("\n");
            sb.append("Type: PLAYER ENTITY\n");
            sb.append("UUID: ").append(playerUuid).append("\n");
            
            // Get position
            ListTag<?> pos = playerData.getListTag("Pos");
            if (pos != null && pos.size() >= 3) {
                sb.append(String.format("Position: [%.2f, %.2f, %.2f]%n",
                    getDoubleFromList(pos, 0),
                    getDoubleFromList(pos, 1),
                    getDoubleFromList(pos, 2)));
            }
            
            // Get dimension
            String dimension = getStringTag(playerData, "Dimension");
            if (dimension != null) {
                sb.append("Dimension: ").append(dimension).append("\n");
            }
            
            // Get game mode
            if (playerData.containsKey("playerGameType")) {
                int gameMode = playerData.getInt("playerGameType");
                String[] gameModes = {"Survival", "Creative", "Adventure", "Spectator"};
                sb.append("Game Mode: ").append(gameMode < gameModes.length ? gameModes[gameMode] : "Unknown").append("\n");
            }
            
            // Log full NBT data
            sb.append("Full NBT Data:\n");
            sb.append(formatNBT(playerData, 1));
            sb.append("\n");
            
            String logEntry = sb.toString();
            writeLogEntry(logEntry);
            
            if (VERBOSE_OUTPUT) {
                System.out.println(logEntry);
            }
            
            entitiesLogged.incrementAndGet();
            
        } catch (IOException e) {
            System.err.printf("[ERROR] Failed to process player %s: %s%n", playerUuid, e.getMessage());
        }
    }
    
    // =============================================================================
    // PROGRESS BAR
    // =============================================================================
    
    private static synchronized void printProgress(String prefix, int current, int total, String suffix) {
        int barLength = 40;
        int filled = (total > 0) ? (barLength * current / total) : barLength;
        double percent = (total > 0) ? (100.0 * current / total) : 100.0;
        
        StringBuilder bar = new StringBuilder();
        for (int i = 0; i < barLength; i++) {
            bar.append(i < filled ? "█" : "░");
        }
        
        String paddedSuffix = String.format("%-20s", suffix);
        System.out.printf("\r%s |%s| %d/%d (%.1f%%) %s", prefix, bar, current, total, percent, paddedSuffix);
    }

    private static void writeLogLine(String line) {
        synchronized (LOG_LOCK) {
            if (logWriter == null) return;
            try {
                logWriter.write(line);
                logWriter.newLine();
            } catch (IOException e) {
                System.err.println("[ERROR] Failed to write log line: " + e.getMessage());
            }
        }
    }

    private static void writeLogEntry(String entry) {
        synchronized (LOG_LOCK) {
            if (logWriter == null) return;
            try {
                logWriter.write(entry);
                if (!entry.endsWith("\n")) {
                    logWriter.newLine();
                }
            } catch (IOException e) {
                System.err.println("[ERROR] Failed to write log entry: " + e.getMessage());
            }
        }
    }

    private static void closeLogWriter() throws IOException {
        synchronized (LOG_LOCK) {
            if (logWriter != null) {
                logWriter.flush();
                logWriter.close();
                logWriter = null;
            }
        }
    }

    private static boolean shouldLogEntityId(String entityId) {
        String filter = normalizeEntityId(ONLY_ENTITY_ID);
        if (filter == null || filter.isEmpty()) return true;
        String normalizedId = normalizeEntityId(entityId);
        return filter.equals(normalizedId);
    }

    private static String normalizeEntityId(String entityId) {
        if (entityId == null) return null;
        String trimmed = entityId.trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.toLowerCase(Locale.ROOT);
    }
}
