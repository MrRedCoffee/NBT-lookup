import net.querz.nbt.io.NamedTag;
import net.querz.nbt.io.NBTInputStream;
import net.querz.nbt.io.NBTOutputStream;
import net.querz.nbt.tag.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Minecraft ItemsAdder Entity Removal Tool
 * Removes ItemsAdder armor stands and item frames from a Minecraft world.
 */
public class RemoveItemsAdderEntities {

    // =============================================================================
    // CONFIGURATION
    // =============================================================================

    private static final boolean DRY_RUN = false;
    private static final boolean VERBOSE_OUTPUT = true;
    private static final String WORLD_PATH = "C:\\Users\\Arthur\\Downloads\\aris\\world";
    private static final int BARRIER_RADIUS = 3;

    private static final Set<String> TARGET_ENTITY_IDS = Set.of(
        "minecraft:armor_stand",
        "minecraft:item_frame",
        "minecraft:glow_item_frame"
    );

    private static final Set<String> BARRIER_BLOCK_IDS = Set.of(
        "minecraft:barrier"
    );

    // Number of threads for parallel processing
    private static final int THREAD_COUNT = Runtime.getRuntime().availableProcessors();

    // Statistics
    private static final AtomicInteger filesProcessed = new AtomicInteger(0);
    private static final AtomicInteger entitiesRemoved = new AtomicInteger(0);

    private static final Map<Long, List<BlockPos>> barrierTargetsByChunk = new ConcurrentHashMap<>();

    private static final int SECTOR_SIZE = 4096;

    // =============================================================================
    // MAIN
    // =============================================================================

    public static void main(String[] args) {
        System.out.println("=".repeat(60));
        System.out.println("ITEMSADDER ENTITY REMOVAL TOOL (Java)");
        System.out.println("=".repeat(60));
        System.out.printf("World Path: %s%n", WORLD_PATH);
        System.out.printf("DRY RUN: %s%n", DRY_RUN);
        System.out.printf("Threads: %d%n", THREAD_COUNT);
        System.out.println("=".repeat(60));
        System.out.println();

        Path worldPath = Paths.get(WORLD_PATH);
        if (!Files.exists(worldPath)) {
            System.err.println("[ERROR] World path does not exist: " + worldPath);
            return;
        }

        long startTime = System.currentTimeMillis();

        // Process entity region files (entities folder - MC 1.17+)
        System.out.println("[INFO] Processing entity region files (entities folder)...");
        int entityRemoved = processEntityRegions(worldPath);
        System.out.printf("[INFO] Removed %d entities from entity region files%n%n", entityRemoved);

        // Process region files (legacy entities)
        System.out.println("[INFO] Processing region files (legacy entities)...");
        int legacyRemoved = processRegionEntities(worldPath);
        System.out.printf("[INFO] Removed %d entities from region files%n%n", legacyRemoved);

        // Remove barrier blocks around removed ItemsAdder entities
        System.out.println("[INFO] Removing barrier blocks around ItemsAdder entities...");
        int barriersRemoved = processBarrierRemoval(worldPath);
        System.out.printf("[INFO] Removed %d barrier blocks%n%n", barriersRemoved);

        long elapsed = System.currentTimeMillis() - startTime;

        // Summary
        System.out.println("=".repeat(60));
        System.out.println("SUMMARY");
        System.out.println("=".repeat(60));
        System.out.printf("Files processed: %d%n", filesProcessed.get());
        System.out.printf("Entities removed: %d%n", entitiesRemoved.get());
        System.out.printf("Time elapsed: %.2f seconds%n", elapsed / 1000.0);
        if (DRY_RUN) {
            System.out.println("\n*** DRY RUN - No changes were saved ***");
        }
        System.out.println("=".repeat(60));
    }

    // =============================================================================
    // ENTITY FILTERING
    // =============================================================================

    private static boolean shouldRemoveEntity(CompoundTag entity) {
        String id = getStringTag(entity, "id");
        if (id == null || !TARGET_ENTITY_IDS.contains(id)) return false;
        return isItemsAdderEntity(entity);
    }

    private static void recordBarrierTargets(CompoundTag entity) {
        ListTag<?> pos = entity.getListTag("Pos");
        if (pos == null || pos.size() < 3) return;

        int baseX = (int) Math.floor(getDoubleFromList(pos, 0));
        int baseY = (int) Math.floor(getDoubleFromList(pos, 1));
        int baseZ = (int) Math.floor(getDoubleFromList(pos, 2));

        for (int dy = -BARRIER_RADIUS; dy <= BARRIER_RADIUS; dy++) {
            for (int dz = -BARRIER_RADIUS; dz <= BARRIER_RADIUS; dz++) {
                for (int dx = -BARRIER_RADIUS; dx <= BARRIER_RADIUS; dx++) {
                    int x = baseX + dx;
                    int y = baseY + dy;
                    int z = baseZ + dz;
                    int chunkX = Math.floorDiv(x, 16);
                    int chunkZ = Math.floorDiv(z, 16);
                    long key = chunkKey(chunkX, chunkZ);
                    barrierTargetsByChunk
                        .computeIfAbsent(key, ignored -> java.util.Collections.synchronizedList(new ArrayList<>()))
                        .add(new BlockPos(x, y, z));
                }
            }
        }
    }

    private static boolean isItemsAdderEntity(CompoundTag entity) {
        if (entity == null) return false;

        // BukkitValues contains ItemsAdder markers
        CompoundTag bukkitValues = entity.getCompoundTag("BukkitValues");
        if (bukkitValues != null) {
            for (String key : bukkitValues.keySet()) {
                String lowered = key.toLowerCase(Locale.ROOT);
                if (lowered.contains("itemsadder")) return true;
            }
        }

        // CustomName contains ItemsAdder labels
        String customName = getStringTag(entity, "CustomName");
        if (customName != null && customName.toLowerCase(Locale.ROOT).contains("itemsadder")) {
            return true;
        }

        // Item data can include ItemsAdder metadata
        if (listHasItemsAdder(entity.getListTag("ArmorItems"))) return true;
        if (listHasItemsAdder(entity.getListTag("HandItems"))) return true;

        CompoundTag item = entity.getCompoundTag("Item");
        if (item != null && itemHasItemsAdder(item)) return true;

        return false;
    }

    private static boolean listHasItemsAdder(ListTag<?> list) {
        if (list == null || list.size() == 0) return false;
        for (int i = 0; i < list.size(); i++) {
            Tag<?> tag = list.get(i);
            if (tag instanceof CompoundTag) {
                if (itemHasItemsAdder((CompoundTag) tag)) return true;
            }
        }
        return false;
    }

    private static boolean itemHasItemsAdder(CompoundTag item) {
        if (item == null) return false;

        CompoundTag components = item.getCompoundTag("components");
        if (components != null) {
            CompoundTag customData = components.getCompoundTag("minecraft:custom_data");
            if (customData != null && customData.containsKey("itemsadder")) {
                return true;
            }
        }

        CompoundTag tag = item.getCompoundTag("tag");
        if (tag != null) {
            if (tag.containsKey("ItemsAdder") || tag.containsKey("itemsadder")) {
                return true;
            }
        }

        return false;
    }

    private static String getStringTag(CompoundTag compound, String key) {
        StringTag tag = compound.getStringTag(key);
        return tag != null ? tag.getValue() : null;
    }

    private static String formatPosition(CompoundTag entity) {
        ListTag<?> pos = entity.getListTag("Pos");
        if (pos != null && pos.size() >= 3) {
            return String.format("[%.2f, %.2f, %.2f]",
                getDoubleFromList(pos, 0),
                getDoubleFromList(pos, 1),
                getDoubleFromList(pos, 2));
        }
        return "[unknown]";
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

    private static int processEntityRegions(Path worldPath) {
        Path entitiesDir = worldPath.resolve("entities");
        if (!Files.exists(entitiesDir)) {
            System.out.println("[INFO] No entities folder found (pre-1.17 world or no entity files)");
            return 0;
        }

        List<File> mcaFiles;
        try (Stream<Path> stream = Files.list(entitiesDir)) {
            mcaFiles = stream
                .filter(p -> p.toString().endsWith(".mca"))
                .map(Path::toFile)
                .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to list entity files: " + e.getMessage());
            return 0;
        }

        int totalFiles = mcaFiles.size();
        System.out.printf("[INFO] Found %d entity region files to process%n", totalFiles);

        AtomicInteger totalRemoved = new AtomicInteger(0);
        AtomicInteger processed = new AtomicInteger(0);

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Future<Integer>> futures = new ArrayList<>();

        for (File mcaFile : mcaFiles) {
            futures.add(executor.submit(() -> {
                int removed = processEntityRegionFile(mcaFile);
                int current = processed.incrementAndGet();
                filesProcessed.incrementAndGet();
                printProgress("Entities", current, totalFiles, mcaFile.getName());
                return removed;
            }));
        }

        for (Future<Integer> future : futures) {
            try {
                totalRemoved.addAndGet(future.get());
            } catch (InterruptedException | ExecutionException e) {
                System.err.println("[ERROR] Task failed: " + e.getMessage());
            }
        }

        executor.shutdown();
        System.out.println();

        return totalRemoved.get();
    }

    private static int processEntityRegionFile(File regionFile) {
        int totalRemoved = 0;

        try {
            byte[] fileData = Files.readAllBytes(regionFile.toPath());
            if (fileData.length < 8192) return 0;

            Map<Integer, byte[]> modifiedChunks = new HashMap<>();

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

                @SuppressWarnings("unchecked")
                ListTag<CompoundTag> entities = (ListTag<CompoundTag>) chunkData.getListTag("Entities");
                if (entities == null || entities.size() == 0) continue;

                int removed = removeEntities(entities, String.format("Entity Region: %s | Chunk %d", regionFile.getName(), chunkIndex));
                if (removed > 0) {
                    totalRemoved += removed;
                    if (!DRY_RUN) {
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        try (DeflaterOutputStream deflater = new DeflaterOutputStream(baos);
                             NBTOutputStream nbtOut = new NBTOutputStream(deflater)) {
                            nbtOut.writeTag(new NamedTag("", chunkData), Tag.DEFAULT_MAX_DEPTH);
                        }
                        modifiedChunks.put(chunkIndex, baos.toByteArray());
                    }
                }
            }

            if (!modifiedChunks.isEmpty() && !DRY_RUN) {
                writeModifiedRegion(regionFile, fileData, modifiedChunks);
                System.out.printf("[INFO] Saved %d modified chunks to %s%n",
                    modifiedChunks.size(), regionFile.getName());
            }

        } catch (IOException e) {
            System.err.printf("[ERROR] Failed to process %s: %s%n", regionFile.getName(), e.getMessage());
        }

        return totalRemoved;
    }

    // =============================================================================
    // REGION FILE PROCESSING (Legacy Entities)
    // =============================================================================

    private static int processRegionEntities(Path worldPath) {
        Path regionDir = worldPath.resolve("region");
        if (!Files.exists(regionDir)) {
            System.err.println("[ERROR] Region directory not found: " + regionDir);
            return 0;
        }

        List<File> mcaFiles;
        try (Stream<Path> stream = Files.list(regionDir)) {
            mcaFiles = stream
                .filter(p -> p.toString().endsWith(".mca"))
                .map(Path::toFile)
                .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to list region files: " + e.getMessage());
            return 0;
        }

        int totalFiles = mcaFiles.size();
        System.out.printf("[INFO] Found %d region files to process%n", totalFiles);

        AtomicInteger totalRemoved = new AtomicInteger(0);
        AtomicInteger processed = new AtomicInteger(0);

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Future<Integer>> futures = new ArrayList<>();

        for (File mcaFile : mcaFiles) {
            futures.add(executor.submit(() -> {
                int removed = processRegionFile(mcaFile);
                int current = processed.incrementAndGet();
                filesProcessed.incrementAndGet();
                printProgress("Regions", current, totalFiles, mcaFile.getName());
                return removed;
            }));
        }

        for (Future<Integer> future : futures) {
            try {
                totalRemoved.addAndGet(future.get());
            } catch (InterruptedException | ExecutionException e) {
                System.err.println("[ERROR] Task failed: " + e.getMessage());
            }
        }

        executor.shutdown();
        System.out.println();

        return totalRemoved.get();
    }

    private static int processRegionFile(File regionFile) {
        int totalRemoved = 0;

        try {
            byte[] fileData = Files.readAllBytes(regionFile.toPath());
            if (fileData.length < 8192) return 0;

            Map<Integer, byte[]> modifiedChunks = new HashMap<>();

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

                CompoundTag level = chunkData.getCompoundTag("Level");
                if (level == null) continue;

                @SuppressWarnings("unchecked")
                ListTag<CompoundTag> entities = (ListTag<CompoundTag>) level.getListTag("Entities");
                if (entities == null || entities.size() == 0) continue;

                int removed = removeEntities(entities, String.format("Region: %s | Chunk %d", regionFile.getName(), chunkIndex));
                if (removed > 0) {
                    totalRemoved += removed;
                    if (!DRY_RUN) {
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        try (DeflaterOutputStream deflater = new DeflaterOutputStream(baos);
                             NBTOutputStream nbtOut = new NBTOutputStream(deflater)) {
                            nbtOut.writeTag(new NamedTag("", chunkData), Tag.DEFAULT_MAX_DEPTH);
                        }
                        modifiedChunks.put(chunkIndex, baos.toByteArray());
                    }
                }
            }

            if (!modifiedChunks.isEmpty() && !DRY_RUN) {
                writeModifiedRegion(regionFile, fileData, modifiedChunks);
                System.out.printf("[INFO] Saved %d modified chunks to %s%n",
                    modifiedChunks.size(), regionFile.getName());
            }

        } catch (IOException e) {
            System.err.printf("[ERROR] Failed to process %s: %s%n", regionFile.getName(), e.getMessage());
        }

        return totalRemoved;
    }

    private static int removeEntities(ListTag<CompoundTag> entities, String context) {
        int removedCount = 0;
        List<Integer> indicesToRemove = new ArrayList<>();

        for (int i = 0; i < entities.size(); i++) {
            CompoundTag entity = entities.get(i);
            if (entity == null) continue;
            if (!shouldRemoveEntity(entity)) continue;

            recordBarrierTargets(entity);

            String id = getStringTag(entity, "id");
            String pos = formatPosition(entity);
            String uuid = formatUuid(entity.getIntArray("UUID"));
            String message = String.format("[REMOVAL] %s | %s | %s | %s", context, id, pos, uuid);

            indicesToRemove.add(i);
            entitiesRemoved.incrementAndGet();
            removedCount++;

            if (VERBOSE_OUTPUT) {
                System.out.println(message);
            }
        }

        for (int idx = indicesToRemove.size() - 1; idx >= 0; idx--) {
            entities.remove((int) indicesToRemove.get(idx));
        }

        return removedCount;
    }

    private static long chunkKey(int chunkX, int chunkZ) {
        return (((long) chunkX) << 32) ^ (chunkZ & 0xFFFFFFFFL);
    }

    private static int[] parseRegionCoords(File regionFile) {
        String name = regionFile.getName();
        if (!name.startsWith("r.") || !name.endsWith(".mca")) return null;
        String[] parts = name.substring(2, name.length() - 4).split("\\.");
        if (parts.length != 2) return null;
        try {
            return new int[] { Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String formatUuid(int[] uuid) {
        if (uuid == null || uuid.length != 4) return "UUID: [missing]";
        return String.format("UUID: %08x-%04x-%04x-%04x-%012x",
            uuid[0], (uuid[1] >> 16) & 0xFFFF, uuid[1] & 0xFFFF,
            (uuid[2] >> 16) & 0xFFFF, ((long) (uuid[2] & 0xFFFF) << 32) | (uuid[3] & 0xFFFFFFFFL));
    }

    /**
     * Write modified chunks back to the region file.
     * This rebuilds the file with proper sector alignment.
     */
    private static void writeModifiedRegion(File regionFile, byte[] originalData,
                                            Map<Integer, byte[]> modifiedChunks) throws IOException {
        int[][] chunkInfo = new int[1024][3];

        for (int i = 0; i < 1024; i++) {
            int headerOffset = i * 4;
            int locationData = ((originalData[headerOffset] & 0xFF) << 16) |
                               ((originalData[headerOffset + 1] & 0xFF) << 8) |
                               (originalData[headerOffset + 2] & 0xFF);
            int sectorCount = originalData[headerOffset + 3] & 0xFF;
            chunkInfo[i][0] = locationData;
            chunkInfo[i][1] = sectorCount;
            chunkInfo[i][2] = 2;
        }

        ByteArrayOutputStream newFile = new ByteArrayOutputStream();
        byte[] newLocationHeader = new byte[4096];
        byte[] newTimestampHeader = Arrays.copyOfRange(originalData, 4096, 8192);
        newFile.write(newLocationHeader);
        newFile.write(newTimestampHeader);

        int currentSector = 2;

        for (int i = 0; i < 1024; i++) {
            byte[] chunkData;

            if (modifiedChunks.containsKey(i)) {
                chunkData = modifiedChunks.get(i);
            } else if (chunkInfo[i][0] != 0 && chunkInfo[i][1] != 0) {
                int origOffset = chunkInfo[i][0] * SECTOR_SIZE;
                int chunkLength = ((originalData[origOffset] & 0xFF) << 24) |
                                  ((originalData[origOffset + 1] & 0xFF) << 16) |
                                  ((originalData[origOffset + 2] & 0xFF) << 8) |
                                  (originalData[origOffset + 3] & 0xFF);
                if (origOffset + 4 + chunkLength <= originalData.length) {
                    chunkData = Arrays.copyOfRange(originalData, origOffset + 5, origOffset + 4 + chunkLength);
                } else {
                    continue;
                }
            } else {
                continue;
            }

            int totalSize = 5 + chunkData.length;
            int sectorsNeeded = (totalSize + SECTOR_SIZE - 1) / SECTOR_SIZE;

            byte[] chunkHeader = new byte[5];
            int dataLength = chunkData.length + 1;
            chunkHeader[0] = (byte) ((dataLength >> 24) & 0xFF);
            chunkHeader[1] = (byte) ((dataLength >> 16) & 0xFF);
            chunkHeader[2] = (byte) ((dataLength >> 8) & 0xFF);
            chunkHeader[3] = (byte) (dataLength & 0xFF);
            chunkHeader[4] = 2;

            int currentPos = newFile.size();
            int expectedPos = currentSector * SECTOR_SIZE;
            if (currentPos < expectedPos) {
                newFile.write(new byte[expectedPos - currentPos]);
            }

            newFile.write(chunkHeader);
            newFile.write(chunkData);

            int written = 5 + chunkData.length;
            int padding = (sectorsNeeded * SECTOR_SIZE) - written;
            if (padding > 0) {
                newFile.write(new byte[padding]);
            }

            int headerOffset = i * 4;
            newLocationHeader[headerOffset] = (byte) ((currentSector >> 16) & 0xFF);
            newLocationHeader[headerOffset + 1] = (byte) ((currentSector >> 8) & 0xFF);
            newLocationHeader[headerOffset + 2] = (byte) (currentSector & 0xFF);
            newLocationHeader[headerOffset + 3] = (byte) sectorsNeeded;

            currentSector += sectorsNeeded;
        }

        byte[] finalData = newFile.toByteArray();
        System.arraycopy(newLocationHeader, 0, finalData, 0, 4096);
        Files.write(regionFile.toPath(), finalData);
    }

    // =============================================================================
    // BARRIER REMOVAL
    // =============================================================================

    private static int processBarrierRemoval(Path worldPath) {
        if (barrierTargetsByChunk.isEmpty()) {
            System.out.println("[INFO] No ItemsAdder entities recorded for barrier removal.");
            return 0;
        }

        Path regionDir = worldPath.resolve("region");
        if (!Files.exists(regionDir)) {
            System.err.println("[ERROR] Region directory not found: " + regionDir);
            return 0;
        }

        List<File> mcaFiles;
        try (Stream<Path> stream = Files.list(regionDir)) {
            mcaFiles = stream
                .filter(p -> p.toString().endsWith(".mca"))
                .map(Path::toFile)
                .collect(Collectors.toList());
        } catch (IOException e) {
            System.err.println("[ERROR] Failed to list region files: " + e.getMessage());
            return 0;
        }

        int totalFiles = mcaFiles.size();
        System.out.printf("[INFO] Found %d region files to process%n", totalFiles);

        AtomicInteger totalRemoved = new AtomicInteger(0);
        AtomicInteger processed = new AtomicInteger(0);

        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        List<Future<Integer>> futures = new ArrayList<>();

        for (File mcaFile : mcaFiles) {
            futures.add(executor.submit(() -> {
                int removed = processRegionFileForBarriers(mcaFile);
                int current = processed.incrementAndGet();
                printProgress("Barriers", current, totalFiles, mcaFile.getName());
                return removed;
            }));
        }

        for (Future<Integer> future : futures) {
            try {
                totalRemoved.addAndGet(future.get());
            } catch (InterruptedException | ExecutionException e) {
                System.err.println("[ERROR] Task failed: " + e.getMessage());
            }
        }

        executor.shutdown();
        System.out.println();

        return totalRemoved.get();
    }

    private static int processRegionFileForBarriers(File regionFile) {
        int[] regionCoords = parseRegionCoords(regionFile);
        if (regionCoords == null) return 0;
        int regionX = regionCoords[0];
        int regionZ = regionCoords[1];

        int totalRemoved = 0;

        try {
            byte[] fileData = Files.readAllBytes(regionFile.toPath());
            if (fileData.length < 8192) return 0;

            Map<Integer, byte[]> modifiedChunks = new HashMap<>();

            for (int chunkIndex = 0; chunkIndex < 1024; chunkIndex++) {
                int chunkX = regionX * 32 + (chunkIndex & 31);
                int chunkZ = regionZ * 32 + (chunkIndex >> 5);
                long key = chunkKey(chunkX, chunkZ);
                List<BlockPos> targets = barrierTargetsByChunk.get(key);
                if (targets == null || targets.isEmpty()) continue;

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

                int removed = removeBarrierBlocksFromChunk(chunkData, targets);
                if (removed > 0) {
                    totalRemoved += removed;
                    if (!DRY_RUN) {
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        try (DeflaterOutputStream deflater = new DeflaterOutputStream(baos);
                             NBTOutputStream nbtOut = new NBTOutputStream(deflater)) {
                            nbtOut.writeTag(new NamedTag("", chunkData), Tag.DEFAULT_MAX_DEPTH);
                        }
                        modifiedChunks.put(chunkIndex, baos.toByteArray());
                    }
                }
            }

            if (!modifiedChunks.isEmpty() && !DRY_RUN) {
                writeModifiedRegion(regionFile, fileData, modifiedChunks);
                System.out.printf("[INFO] Saved %d modified chunks to %s%n",
                    modifiedChunks.size(), regionFile.getName());
            }

        } catch (IOException e) {
            System.err.printf("[ERROR] Failed to process %s: %s%n", regionFile.getName(), e.getMessage());
        }

        return totalRemoved;
    }

    private static int removeBarrierBlocksFromChunk(CompoundTag chunkData, List<BlockPos> targets) {
        ListTag<CompoundTag> sections = getSections(chunkData);
        if (sections == null || sections.size() == 0) return 0;

        Map<Integer, CompoundTag> sectionByY = new HashMap<>();
        for (int i = 0; i < sections.size(); i++) {
            CompoundTag section = sections.get(i);
            int sectionY = getSectionY(section);
            sectionByY.put(sectionY, section);
        }

        Map<Integer, List<BlockPos>> positionsBySection = new HashMap<>();
        for (BlockPos pos : targets) {
            int sectionY = Math.floorDiv(pos.y, 16);
            if (!sectionByY.containsKey(sectionY)) continue;
            positionsBySection
                .computeIfAbsent(sectionY, ignored -> new ArrayList<>())
                .add(pos);
        }

        int removed = 0;
        for (Map.Entry<Integer, List<BlockPos>> entry : positionsBySection.entrySet()) {
            CompoundTag section = sectionByY.get(entry.getKey());
            removed += removeBarrierBlocksFromSection(section, entry.getValue());
        }

        return removed;
    }

    private static ListTag<CompoundTag> getSections(CompoundTag chunkData) {
        @SuppressWarnings("unchecked")
        ListTag<CompoundTag> sections = (ListTag<CompoundTag>) chunkData.getListTag("sections");
        if (sections != null) return sections;
        @SuppressWarnings("unchecked")
        ListTag<CompoundTag> legacySections = (ListTag<CompoundTag>) chunkData.getListTag("Sections");
        if (legacySections != null) return legacySections;

        CompoundTag level = chunkData.getCompoundTag("Level");
        if (level != null) {
            @SuppressWarnings("unchecked")
            ListTag<CompoundTag> levelSections = (ListTag<CompoundTag>) level.getListTag("Sections");
            return levelSections;
        }

        return null;
    }

    private static int getSectionY(CompoundTag section) {
        Tag<?> yTag = section.get("Y");
        if (yTag instanceof ByteTag) return ((ByteTag) yTag).asByte();
        if (yTag instanceof IntTag) return ((IntTag) yTag).asInt();
        if (yTag instanceof ShortTag) return ((ShortTag) yTag).asShort();
        return 0;
    }

    private static int removeBarrierBlocksFromSection(CompoundTag section, List<BlockPos> targets) {
        BlockStateHolder holder = getBlockStateHolder(section);
        if (holder == null || holder.palette == null || holder.palette.size() == 0) return 0;

        int barrierIndex = findPaletteIndex(holder.palette, BARRIER_BLOCK_IDS);
        if (barrierIndex < 0) return 0;

        int oldPaletteSize = holder.palette.size();
        int oldBits = bitsForPalette(oldPaletteSize);
        int[] indices = unpackBlockStates(holder.data, oldBits);

        boolean hasBarrier = false;
        for (BlockPos pos : targets) {
            int index = blockIndex(pos);
            if (indices[index] == barrierIndex) {
                hasBarrier = true;
                break;
            }
        }
        if (!hasBarrier) return 0;

        int airIndex = findPaletteIndex(holder.palette, Set.of("minecraft:air"));
        if (airIndex < 0) {
            holder.palette.add(createPaletteEntry("minecraft:air"));
            airIndex = holder.palette.size() - 1;
        }

        int removed = 0;
        for (BlockPos pos : targets) {
            int index = blockIndex(pos);
            if (indices[index] == barrierIndex) {
                indices[index] = airIndex;
                removed++;
            }
        }

        if (removed == 0) return 0;

        int newBits = bitsForPalette(holder.palette.size());
        long[] newData = packBlockStates(indices, newBits);
        holder.setData(newData);
        return removed;
    }

    private static int blockIndex(BlockPos pos) {
        int x = Math.floorMod(pos.x, 16);
        int y = Math.floorMod(pos.y, 16);
        int z = Math.floorMod(pos.z, 16);
        return (y * 16 + z) * 16 + x;
    }

    private static int bitsForPalette(int paletteSize) {
        if (paletteSize <= 1) return 4;
        int bits = 32 - Integer.numberOfLeadingZeros(paletteSize - 1);
        return Math.max(4, bits);
    }

    private static int[] unpackBlockStates(long[] data, int bitsPerBlock) {
        int[] indices = new int[4096];
        if (data == null || data.length == 0) return indices;

        long mask = (1L << bitsPerBlock) - 1L;
        for (int i = 0; i < 4096; i++) {
            long bitIndex = (long) i * bitsPerBlock;
            int startLong = (int) (bitIndex >>> 6);
            int startOffset = (int) (bitIndex & 63);
            long value = data[startLong] >>> startOffset;
            int remaining = 64 - startOffset;
            if (remaining < bitsPerBlock && startLong + 1 < data.length) {
                value |= data[startLong + 1] << remaining;
            }
            indices[i] = (int) (value & mask);
        }
        return indices;
    }

    private static long[] packBlockStates(int[] indices, int bitsPerBlock) {
        long mask = (1L << bitsPerBlock) - 1L;
        int dataLength = (int) Math.ceil(4096L * bitsPerBlock / 64.0);
        long[] data = new long[dataLength];

        for (int i = 0; i < 4096; i++) {
            long value = indices[i] & mask;
            long bitIndex = (long) i * bitsPerBlock;
            int startLong = (int) (bitIndex >>> 6);
            int startOffset = (int) (bitIndex & 63);

            data[startLong] = (data[startLong] & ~(mask << startOffset)) | (value << startOffset);
            int remaining = 64 - startOffset;
            if (remaining < bitsPerBlock) {
                data[startLong + 1] = (data[startLong + 1] & ~(mask >>> remaining)) | (value >>> remaining);
            }
        }
        return data;
    }

    private static int findPaletteIndex(ListTag<CompoundTag> palette, Set<String> names) {
        for (int i = 0; i < palette.size(); i++) {
            CompoundTag entry = palette.get(i);
            String name = getStringTag(entry, "Name");
            if (name != null && names.contains(name)) return i;
        }
        return -1;
    }

    private static CompoundTag createPaletteEntry(String name) {
        CompoundTag entry = new CompoundTag();
        entry.putString("Name", name);
        return entry;
    }

    private static BlockStateHolder getBlockStateHolder(CompoundTag section) {
        CompoundTag blockStates = section.getCompoundTag("block_states");
        if (blockStates != null) {
            @SuppressWarnings("unchecked")
            ListTag<CompoundTag> palette = (ListTag<CompoundTag>) blockStates.getListTag("palette");
            long[] data = blockStates.getLongArray("data");
            return new BlockStateHolder(blockStates, palette, data, true);
        }

        @SuppressWarnings("unchecked")
        ListTag<CompoundTag> palette = (ListTag<CompoundTag>) section.getListTag("Palette");
        if (palette != null) {
            long[] data = section.getLongArray("BlockStates");
            return new BlockStateHolder(section, palette, data, false);
        }

        return null;
    }

    private static class BlockStateHolder {
        final CompoundTag owner;
        final ListTag<CompoundTag> palette;
        final boolean modern;
        long[] data;

        BlockStateHolder(CompoundTag owner, ListTag<CompoundTag> palette, long[] data, boolean modern) {
            this.owner = owner;
            this.palette = palette;
            this.data = data;
            this.modern = modern;
        }

        void setData(long[] newData) {
            this.data = newData;
            if (modern) {
                owner.putLongArray("data", newData);
            } else {
                owner.putLongArray("BlockStates", newData);
            }
        }
    }

    private static class BlockPos {
        final int x;
        final int y;
        final int z;

        BlockPos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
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
}
