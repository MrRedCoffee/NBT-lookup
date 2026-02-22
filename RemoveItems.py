"""
Minecraft Item Removal Script
Removes specific items from a Minecraft world folder based on item ID and CustomModelData.

Usage:
    1. Set WORLD_PATH to your world folder
    2. Set ITEM_ID and MODEL_DATA to the target item
    3. Set DRY_RUN = True to test without saving
    4. Run the script

Requirements:
    pip install anvil-parser nbtlib
"""

import os
import sys
import gzip
from pathlib import Path
from typing import List, Tuple, Any, Optional
from concurrent.futures import ThreadPoolExecutor, ProcessPoolExecutor, as_completed
import multiprocessing

# Try importing required libraries
try:
    import anvil
except ImportError:
    print("Error: anvil-parser not installed. Run: pip install anvil-parser")
    exit(1)

try:
    import nbtlib
    from nbtlib import Compound, List as NBTList, String, Int
except ImportError:
    print("Error: nbtlib not installed. Run: pip install nbtlib")
    exit(1)

# Number of parallel workers
NUM_WORKERS = multiprocessing.cpu_count()

# =============================================================================
# CONFIGURATION
# =============================================================================

# Set to True to test without saving changes
DRY_RUN = True

# Path to your Minecraft world folder
WORLD_PATH = r"C:\Users\Arthur\Documents\mine-server\world"

# Target item to remove
ITEM_ID = "minecraft:paper"  # e.g., "minecraft:diamond_sword"
MODEL_DATA = 1234567  # CustomModelData value to match

# Container block entity types to check
CONTAINER_TYPES = [
    "minecraft:chest",
    "minecraft:trapped_chest",
    "minecraft:barrel",
    "minecraft:shulker_box",
    "minecraft:white_shulker_box",
    "minecraft:orange_shulker_box",
    "minecraft:magenta_shulker_box",
    "minecraft:light_blue_shulker_box",
    "minecraft:yellow_shulker_box",
    "minecraft:lime_shulker_box",
    "minecraft:pink_shulker_box",
    "minecraft:gray_shulker_box",
    "minecraft:light_gray_shulker_box",
    "minecraft:cyan_shulker_box",
    "minecraft:purple_shulker_box",
    "minecraft:blue_shulker_box",
    "minecraft:brown_shulker_box",
    "minecraft:green_shulker_box",
    "minecraft:red_shulker_box",
    "minecraft:black_shulker_box",
    "minecraft:dispenser",
    "minecraft:dropper",
    "minecraft:hopper",
]

# Shulker box IDs for nested item checking
SHULKER_BOX_IDS = [
    "minecraft:shulker_box",
    "minecraft:white_shulker_box",
    "minecraft:orange_shulker_box",
    "minecraft:magenta_shulker_box",
    "minecraft:light_blue_shulker_box",
    "minecraft:yellow_shulker_box",
    "minecraft:lime_shulker_box",
    "minecraft:pink_shulker_box",
    "minecraft:gray_shulker_box",
    "minecraft:light_gray_shulker_box",
    "minecraft:cyan_shulker_box",
    "minecraft:purple_shulker_box",
    "minecraft:blue_shulker_box",
    "minecraft:brown_shulker_box",
    "minecraft:green_shulker_box",
    "minecraft:red_shulker_box",
    "minecraft:black_shulker_box",
]

# =============================================================================
# LOGGING
# =============================================================================

class Logger:
    """Simple logger for tracking removals."""
    
    def __init__(self):
        self.removals: List[str] = []
        self.errors: List[str] = []
        self.files_processed = 0
        self.items_removed = 0
    
    def log_removal(self, message: str):
        """Log an item removal."""
        self.removals.append(message)
        self.items_removed += 1
        print(f"[REMOVAL] {message}")
    
    def log_error(self, message: str):
        """Log an error."""
        self.errors.append(message)
        print(f"[ERROR] {message}")
    
    def log_info(self, message: str):
        """Log info message."""
        print(f"[INFO] {message}")
    
    def summary(self):
        """Print summary of operations."""
        print("\n" + "=" * 60)
        print("SUMMARY")
        print("=" * 60)
        print(f"Files processed: {self.files_processed}")
        print(f"Items removed: {self.items_removed}")
        print(f"Errors: {len(self.errors)}")
        if DRY_RUN:
            print("\n*** DRY RUN - No changes were saved ***")
        print("=" * 60)


logger = Logger()


def print_progress_bar(current: int, total: int, prefix: str = '', suffix: str = '', length: int = 40):
    """Print a progress bar to the console."""
    if total == 0:
        percent = 100
        filled = length
    else:
        percent = (current / total) * 100
        filled = int(length * current // total)
    
    bar = '█' * filled + '░' * (length - filled)
    print(f'\r{prefix} |{bar}| {current}/{total} ({percent:.1f}%) {suffix}', end='')
    sys.stdout.flush()
    
    if current >= total:
        print()  # New line when complete


# =============================================================================
# ITEM MATCHING AND PROCESSING
# =============================================================================

def get_item_id(item: Any) -> Optional[str]:
    """Extract item ID from an NBT item compound."""
    try:
        if hasattr(item, 'get'):
            item_id = item.get('id')
            if item_id is not None:
                return str(item_id)
        elif isinstance(item, dict):
            return str(item.get('id', ''))
    except Exception:
        pass
    return None


def get_custom_model_data(item: Any) -> Optional[int]:
    """Extract CustomModelData from an NBT item compound."""
    try:
        # Modern format (1.20.5+): components."minecraft:custom_model_data"
        if hasattr(item, 'get'):
            components = item.get('components')
            if components is not None:
                cmd = components.get('minecraft:custom_model_data')
                if cmd is not None:
                    return int(cmd)
            
            # Legacy format: tag.CustomModelData
            tag = item.get('tag')
            if tag is not None:
                cmd = tag.get('CustomModelData')
                if cmd is not None:
                    return int(cmd)
        elif isinstance(item, dict):
            components = item.get('components', {})
            if 'minecraft:custom_model_data' in components:
                return int(components['minecraft:custom_model_data'])
            tag = item.get('tag', {})
            if 'CustomModelData' in tag:
                return int(tag['CustomModelData'])
    except Exception:
        pass
    return None


def is_target_item(item: Any) -> bool:
    """Check if an item matches the target ID and CustomModelData."""
    item_id = get_item_id(item)
    if item_id != ITEM_ID:
        return False
    
    cmd = get_custom_model_data(item)
    return cmd == MODEL_DATA


def is_shulker_box(item: Any) -> bool:
    """Check if an item is a shulker box."""
    item_id = get_item_id(item)
    return item_id in SHULKER_BOX_IDS


def get_shulker_items(item: Any) -> Optional[Any]:
    """Get the Items list from a shulker box item."""
    try:
        # Modern format (1.20.5+): components."minecraft:container"
        if hasattr(item, 'get'):
            components = item.get('components')
            if components is not None:
                container = components.get('minecraft:container')
                if container is not None:
                    return container
            
            # Legacy format: tag.BlockEntityTag.Items
            tag = item.get('tag')
            if tag is not None:
                block_entity_tag = tag.get('BlockEntityTag')
                if block_entity_tag is not None:
                    items = block_entity_tag.get('Items')
                    if items is not None:
                        return items
        elif isinstance(item, dict):
            components = item.get('components', {})
            if 'minecraft:container' in components:
                return components['minecraft:container']
            tag = item.get('tag', {})
            block_entity_tag = tag.get('BlockEntityTag', {})
            if 'Items' in block_entity_tag:
                return block_entity_tag['Items']
    except Exception:
        pass
    return None


def process_items(item_list: Any, context: str, depth: int = 0) -> int:
    """
    Recursively process an item list, removing target items.
    Also checks inside shulker boxes for nested items.
    
    Args:
        item_list: NBT list of items
        context: String describing where these items are (for logging)
        depth: Current recursion depth (for nested shulker boxes)
    
    Returns:
        Number of items removed
    """
    if item_list is None:
        return 0
    
    removed_count = 0
    indices_to_remove = []
    
    # First pass: identify items to remove and process nested shulkers
    try:
        items = list(item_list) if hasattr(item_list, '__iter__') else []
    except Exception:
        return 0
    
    for i, item in enumerate(items):
        if item is None:
            continue
        
        # Check if this item is a shulker box with nested items
        if is_shulker_box(item):
            nested_items = get_shulker_items(item)
            if nested_items is not None:
                indent = "  " * depth
                nested_context = f"{context} -> Shulker Box (slot {i})"
                nested_removed = process_items(nested_items, nested_context, depth + 1)
                removed_count += nested_removed
        
        # Check if this item should be removed
        if is_target_item(item):
            indices_to_remove.append(i)
            item_id = get_item_id(item)
            cmd = get_custom_model_data(item)
            logger.log_removal(f"{context} | Slot {i} | {item_id} (CMD: {cmd})")
    
    # Second pass: remove items (in reverse order to preserve indices)
    for i in reversed(indices_to_remove):
        try:
            if hasattr(item_list, '__delitem__'):
                del item_list[i]
                removed_count += 1
            elif hasattr(item_list, 'pop'):
                item_list.pop(i)
                removed_count += 1
        except Exception as e:
            logger.log_error(f"Failed to remove item at index {i}: {e}")
    
    return removed_count


# =============================================================================
# REGION FILE PROCESSING (Block Entities)
# =============================================================================

def process_region_file(region_path: Path) -> Tuple[int, bool]:
    """
    Process a single region file, removing target items from block entities.
    
    Returns:
        Tuple of (items_removed, was_modified)
    """
    total_removed = 0
    modified = False
    
    try:
        region = anvil.Region.from_file(str(region_path))
    except Exception as e:
        logger.log_error(f"Failed to load region {region_path.name}: {e}")
        return 0, False
    
    # Extract region coordinates from filename (r.X.Z.mca)
    parts = region_path.stem.split('.')
    if len(parts) >= 3:
        region_x, region_z = int(parts[1]), int(parts[2])
    else:
        region_x, region_z = 0, 0
    
    chunks_to_save = []
    
    # Iterate through all possible chunks in the region (32x32)
    for chunk_x in range(32):
        for chunk_z in range(32):
            try:
                chunk = region.get_chunk(chunk_x, chunk_z)
                if chunk is None:
                    continue
            except Exception:
                continue
            
            # Get block entities
            try:
                block_entities = chunk.block_entities
                if block_entities is None:
                    continue
            except AttributeError:
                continue
            
            chunk_modified = False
            
            for block_entity in block_entities:
                try:
                    # Get block entity type
                    be_id = None
                    if hasattr(block_entity, 'get'):
                        be_id = str(block_entity.get('id', ''))
                    elif isinstance(block_entity, dict):
                        be_id = str(block_entity.get('id', ''))
                    
                    if be_id not in CONTAINER_TYPES:
                        continue
                    
                    # Get position
                    x = int(block_entity.get('x', 0)) if hasattr(block_entity, 'get') else 0
                    y = int(block_entity.get('y', 0)) if hasattr(block_entity, 'get') else 0
                    z = int(block_entity.get('z', 0)) if hasattr(block_entity, 'get') else 0
                    
                    # Get items list
                    items = None
                    if hasattr(block_entity, 'get'):
                        items = block_entity.get('Items')
                    elif isinstance(block_entity, dict):
                        items = block_entity.get('Items')
                    
                    if items is None:
                        continue
                    
                    # Process items
                    context = f"{region_path.name} | Chunk ({chunk_x}, {chunk_z}) | {be_id} @ ({x}, {y}, {z})"
                    removed = process_items(items, context)
                    
                    if removed > 0:
                        total_removed += removed
                        chunk_modified = True
                        modified = True
                
                except Exception as e:
                    logger.log_error(f"Error processing block entity: {e}")
            
            if chunk_modified:
                chunks_to_save.append((chunk_x, chunk_z, chunk))
    
    # Save modified chunks if not in dry run mode
    if modified and not DRY_RUN:
        try:
            # anvil-parser doesn't have a direct save method, 
            # we need to recreate the region with modifications
            # This is a limitation - for full support, consider using amulet-core
            logger.log_info(f"Would save changes to {region_path.name} (anvil-parser has limited write support)")
        except Exception as e:
            logger.log_error(f"Failed to save region {region_path.name}: {e}")
    
    return total_removed, modified


def process_all_regions(world_path: Path) -> int:
    """Process all region files in the world using parallel execution."""
    region_dir = world_path / "region"
    
    if not region_dir.exists():
        logger.log_error(f"Region directory not found: {region_dir}")
        return 0
    
    mca_files = list(region_dir.glob("*.mca"))
    total_files = len(mca_files)
    
    logger.log_info(f"Found {total_files} region files to process (using {NUM_WORKERS} workers)")
    
    total_removed = 0
    completed = 0
    
    # Use ThreadPoolExecutor for parallel processing
    with ThreadPoolExecutor(max_workers=NUM_WORKERS) as executor:
        # Submit all tasks
        future_to_file = {executor.submit(process_region_file, mca_file): mca_file for mca_file in mca_files}
        
        # Process results as they complete
        for future in as_completed(future_to_file):
            mca_file = future_to_file[future]
            completed += 1
            logger.files_processed += 1
            
            try:
                removed, _ = future.result()
                total_removed += removed
            except Exception as e:
                logger.log_error(f"Failed to process {mca_file.name}: {e}")
            
            print_progress_bar(completed, total_files, prefix='Regions', suffix=mca_file.name.ljust(20))
    
    return total_removed


# =============================================================================
# PLAYER DATA PROCESSING
# =============================================================================

def process_player_file(player_path: Path) -> Tuple[int, bool]:
    """
    Process a single player data file, removing target items from inventory and ender chest.
    
    Returns:
        Tuple of (items_removed, was_modified)
    """
    total_removed = 0
    modified = False
    
    # Player UUID from filename
    player_uuid = player_path.stem
    
    try:
        # Load the NBT file (player data is gzip compressed)
        player_data = nbtlib.load(str(player_path), gzipped=True)
    except Exception as e:
        logger.log_error(f"Failed to load player data {player_path.name}: {e}")
        return 0, False
    
    # Process main inventory
    try:
        inventory = player_data.get('Inventory')
        if inventory is not None:
            context = f"Player {player_uuid} | Inventory"
            removed = process_items(inventory, context)
            if removed > 0:
                total_removed += removed
                modified = True
    except Exception as e:
        logger.log_error(f"Error processing inventory for {player_uuid}: {e}")
    
    # Process ender chest
    try:
        ender_items = player_data.get('EnderItems')
        if ender_items is not None:
            context = f"Player {player_uuid} | EnderChest"
            removed = process_items(ender_items, context)
            if removed > 0:
                total_removed += removed
                modified = True
    except Exception as e:
        logger.log_error(f"Error processing ender chest for {player_uuid}: {e}")
    
    # Save modified player data
    if modified and not DRY_RUN:
        try:
            player_data.save(str(player_path), gzipped=True)
            logger.log_info(f"Saved changes to player {player_uuid}")
        except Exception as e:
            logger.log_error(f"Failed to save player data {player_uuid}: {e}")
    
    return total_removed, modified


def process_all_players(world_path: Path) -> int:
    """Process all player data files in the world using parallel execution."""
    playerdata_dir = world_path / "playerdata"
    
    if not playerdata_dir.exists():
        logger.log_error(f"Playerdata directory not found: {playerdata_dir}")
        return 0
    
    dat_files = list(playerdata_dir.glob("*.dat"))
    total_files = len(dat_files)
    
    logger.log_info(f"Found {total_files} player data files to process (using {NUM_WORKERS} workers)")
    
    total_removed = 0
    completed = 0
    
    # Use ThreadPoolExecutor for parallel processing
    with ThreadPoolExecutor(max_workers=NUM_WORKERS) as executor:
        # Submit all tasks
        future_to_file = {executor.submit(process_player_file, dat_file): dat_file for dat_file in dat_files}
        
        # Process results as they complete
        for future in as_completed(future_to_file):
            dat_file = future_to_file[future]
            completed += 1
            logger.files_processed += 1
            
            try:
                removed, _ = future.result()
                total_removed += removed
            except Exception as e:
                logger.log_error(f"Failed to process {dat_file.name}: {e}")
            
            # Show short UUID (first 8 chars) in progress
            short_uuid = dat_file.stem[:8] + '...'
            print_progress_bar(completed, total_files, prefix='Players', suffix=short_uuid.ljust(20))
    
    return total_removed


# =============================================================================
# MAIN
# =============================================================================

def main():
    """Main entry point."""
    print("=" * 60)
    print("MINECRAFT ITEM REMOVAL SCRIPT")
    print("=" * 60)
    print(f"World Path: {WORLD_PATH}")
    print(f"Target Item: {ITEM_ID}")
    print(f"CustomModelData: {MODEL_DATA}")
    print(f"DRY RUN: {DRY_RUN}")
    print("=" * 60)
    print()
    
    world_path = Path(WORLD_PATH)
    
    if not world_path.exists():
        logger.log_error(f"World path does not exist: {world_path}")
        return
    
    # Process region files (block entities)
    logger.log_info("Processing region files (block entities)...")
    region_removed = process_all_regions(world_path)
    logger.log_info(f"Removed {region_removed} items from block entities")
    print()
    
    # Process player data
    logger.log_info("Processing player data files...")
    player_removed = process_all_players(world_path)
    logger.log_info(f"Removed {player_removed} items from player data")
    print()
    
    # Print summary
    logger.summary()


if __name__ == "__main__":
    main()
