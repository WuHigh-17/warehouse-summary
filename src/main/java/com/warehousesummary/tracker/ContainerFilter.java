package com.warehousesummary.tracker;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;

import com.warehousesummary.WarehouseSummary;
import com.warehousesummary.config.Configs;
import com.warehousesummary.data.WarehouseDataManager;

/**
 * Three-layer filter for openable warehouse containers:
 * 1. Type whitelist: only standard GUI-backed BaseContainerBlockEntity blocks (excludes Beehives,
 *    Chiseled Bookshelves, Shelves, Decorated Pots, Jukeboxes, Lecterns, Campfires, Ender Chests)
 *    plus user-configured ignored block IDs.
 * 2. Physical openability check: vanilla chest top obstruction and shulker box lid clearance.
 * 3. Session failure breaker: positions that repeatedly fail to open (e.g. plugin-locked chests)
 *    are temporarily ignored for auto-probing and unscanned highlighting until opened manually.
 */
public class ContainerFilter
{
    private static final int MAX_PROBE_FAILURES = 2;

    private static final Map<BlockPos, Integer> PROBE_FAILURE_COUNTS = new HashMap<>();
    private static final Set<BlockPos> SESSION_UNOPENABLE_POSITIONS = new HashSet<>();

    private ContainerFilter()
    {
    }

    /**
     * Layer 1: Checks whether the block entity is a standard menu-backed storage container
     * and not listed in the user's ignored block list.
     */
    public static boolean isSupportedContainer(@Nullable Level level, @Nullable BlockPos pos)
    {
        if (level == null || pos == null || !level.hasChunkAt(pos))
        {
            return false;
        }

        BlockEntity be = level.getBlockEntity(pos);
        return isSupportedContainerBlockEntity(level, pos, be);
    }

    public static boolean isSupportedContainerBlockEntity(@Nullable Level level, @Nullable BlockPos pos, @Nullable BlockEntity be)
    {
        if (level == null || pos == null || !(be instanceof BaseContainerBlockEntity))
        {
            return false;
        }

        BlockState state = level.getBlockState(pos);
        return !isBlockIgnoredByConfig(state);
    }

    public static boolean isBlockIgnoredByConfig(BlockState state)
    {
        List<String> ignored = Configs.Generic.IGNORED_CONTAINER_BLOCKS.getStrings();

        if (ignored.isEmpty())
        {
            return false;
        }

        Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());

        if (blockId == null)
        {
            return false;
        }

        String idStr = blockId.toString();

        for (String entry : ignored)
        {
            if (entry != null && idStr.equalsIgnoreCase(entry.trim()))
            {
                return true;
            }
        }

        return false;
    }

    /**
     * Layer 2: Checks vanilla physical openability (chest top obstruction, shulker box lid clearance).
     */
    public static boolean isPhysicallyOpenable(@Nullable Level level, @Nullable BlockPos pos)
    {
        if (level == null || pos == null || !level.hasChunkAt(pos))
        {
            return false;
        }

        BlockState state = level.getBlockState(pos);

        if (state.getBlock() instanceof ChestBlock)
        {
            if (ChestBlock.isChestBlockedAt(level, pos))
            {
                return false;
            }

            ChestType chestType = state.getValue(ChestBlock.TYPE);

            if (chestType != ChestType.SINGLE)
            {
                BlockPos connectedPos = pos.relative(ChestBlock.getConnectedDirection(state));

                if (level.hasChunkAt(connectedPos) && ChestBlock.isChestBlockedAt(level, connectedPos))
                {
                    return false;
                }
            }

            return true;
        }

        if (state.getBlock() instanceof ShulkerBoxBlock)
        {
            Direction facing = state.getValue(ShulkerBoxBlock.FACING);
            AABB lidClearance = createShulkerLidClearanceBox(pos, facing);
            return level.noCollision(lidClearance);
        }

        return true;
    }

    private static AABB createShulkerLidClearanceBox(BlockPos pos, Direction facing)
    {
        double eps = 0.001;
        double x = pos.getX();
        double y = pos.getY();
        double z = pos.getZ();

        return switch (facing)
        {
            case UP    -> new AABB(x + eps, y + 1.0 + eps, z + eps, x + 1.0 - eps, y + 1.5 - eps, z + 1.0 - eps);
            case DOWN  -> new AABB(x + eps, y - 0.5 + eps, z + eps, x + 1.0 - eps, y - eps,       z + 1.0 - eps);
            case EAST  -> new AABB(x + 1.0 + eps, y + eps, z + eps, x + 1.5 - eps, y + 1.0 - eps, z + 1.0 - eps);
            case WEST  -> new AABB(x - 0.5 + eps, y + eps, z + eps, x - eps,       y + 1.0 - eps, z + 1.0 - eps);
            case SOUTH -> new AABB(x + eps, y + eps, z + 1.0 + eps, x + 1.0 - eps, y + 1.0 - eps, z + 1.5 - eps);
            case NORTH -> new AABB(x + eps, y + eps, z - 0.5 + eps, x + 1.0 - eps, y + 1.0 - eps, z - eps);
        };
    }

    /**
     * Combined check for warehouse scanning and unscanned highlighting (Layers 1 + 2 + 3 + Blacklist).
     */
    public static boolean isOpenableWarehouseContainer(@Nullable Level level, @Nullable BlockPos pos, @Nullable BlockEntity be)
    {
        if (!isSupportedContainerBlockEntity(level, pos, be))
        {
            return false;
        }

        if (WarehouseDataManager.getInstance().isPosInActiveBlacklist(pos))
        {
            return false;
        }

        if (isSessionUnopenable(pos))
        {
            return false;
        }

        return isPhysicallyOpenable(level, pos);
    }

    /**
     * Combined check for active nearby auto-probing (includes optional trapped chest skip).
     */
    public static boolean isEligibleForAutoProbe(@Nullable Level level, @Nullable BlockPos pos)
    {
        if (level == null || pos == null || !level.hasChunkAt(pos))
        {
            return false;
        }

        BlockEntity be = level.getBlockEntity(pos);

        if (!isOpenableWarehouseContainer(level, pos, be))
        {
            return false;
        }

        if (Configs.Generic.PROBE_SKIP_TRAPPED_CHESTS.getBooleanValue())
        {
            BlockState state = level.getBlockState(pos);

            if (state.getBlock() instanceof TrappedChestBlock)
            {
                return false;
            }
        }

        return true;
    }

    /**
     * Layer 3: Record an auto-probe timeout/rejection for a block position.
     */
    public static void recordProbeFailure(@Nullable Level level, BlockPos pos)
    {
        BlockPos immutable = pos.immutable();
        int count = PROBE_FAILURE_COUNTS.merge(immutable, 1, Integer::sum);

        if (count >= MAX_PROBE_FAILURES)
        {
            SESSION_UNOPENABLE_POSITIONS.add(immutable);
            BlockPos connected = getConnectedDoubleChestPos(level, immutable);

            if (connected != null)
            {
                SESSION_UNOPENABLE_POSITIONS.add(connected);
            }

            WarehouseSummary.debugLog("Marked container at {} as session-unopenable after {} failed probes", immutable, count);
        }
    }

    /**
     * Clears any failure count or session blocklist entry once a container opens successfully.
     */
    public static void markOpenSuccess(@Nullable Level level, BlockPos pos)
    {
        BlockPos immutable = pos.immutable();
        PROBE_FAILURE_COUNTS.remove(immutable);
        SESSION_UNOPENABLE_POSITIONS.remove(immutable);

        BlockPos connected = getConnectedDoubleChestPos(level, immutable);

        if (connected != null)
        {
            PROBE_FAILURE_COUNTS.remove(connected);
            SESSION_UNOPENABLE_POSITIONS.remove(connected);
        }
    }

    public static boolean isSessionUnopenable(@Nullable BlockPos pos)
    {
        return pos != null && SESSION_UNOPENABLE_POSITIONS.contains(pos);
    }

    public static void resetSessionState()
    {
        PROBE_FAILURE_COUNTS.clear();
        SESSION_UNOPENABLE_POSITIONS.clear();
    }

    @Nullable
    public static BlockPos getConnectedDoubleChestPos(@Nullable Level level, BlockPos pos)
    {
        if (level == null || !level.hasChunkAt(pos))
        {
            return null;
        }

        BlockState state = level.getBlockState(pos);

        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE)
        {
            return pos.relative(ChestBlock.getConnectedDirection(state)).immutable();
        }

        return null;
    }
}
