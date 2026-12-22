package com.warehousesummary.data;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.util.FileUtils;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;
import fi.dy.masa.malilib.util.WorldUtils;
import fi.dy.masa.malilib.util.data.json.JsonUtils;

import com.warehousesummary.Reference;
import com.warehousesummary.WarehouseSummary;
import com.warehousesummary.cache.ContainerSnapshot;
import com.warehousesummary.config.Configs;
import com.warehousesummary.render.WarehouseOverlayRenderer;
import com.warehousesummary.selection.ExclusionBox;
import com.warehousesummary.selection.SelectedCorner;
import com.warehousesummary.selection.WarehouseRegion;
import com.warehousesummary.share.WarehouseShareCodec.SharedBlacklistEntry;
import com.warehousesummary.share.WarehouseShareCodec.SharedWarehousePayload;
import com.warehousesummary.tracker.ActiveContainerProber;
import com.warehousesummary.tracker.ContainerFilter;

public class WarehouseDataManager
{
    private static final WarehouseDataManager INSTANCE = new WarehouseDataManager();
    private static final int DATA_VERSION = 2;

    private final List<WarehouseRegion> warehouses = new ArrayList<>();
    private final Map<BlockPos, ContainerSnapshot> containerCache = new LinkedHashMap<>();
    private final Map<String, DimensionStore> remoteDimensionCache = new LinkedHashMap<>();
    @Nullable private String activeWarehouseId;
    @Nullable private String editingBlacklistId;
    @Nullable private String currentContextId;
    @Nullable private String currentDimensionId;
    private boolean dimensionDataLoaded;

    // Warehouse browsing mode: Auto follows currentDimensionId; manual allows inspecting other dimensions
    private boolean autoDimensionView = true;
    @Nullable private String viewingDimensionId;
    @Nullable private String viewingWarehouseId;

    private WarehouseDataManager()
    {
    }

    public static WarehouseDataManager getInstance()
    {
        return INSTANCE;
    }

    public static boolean isTrackableContainer(@Nullable Level level, @Nullable BlockPos pos)
    {
        return ContainerFilter.isSupportedContainer(level, pos);
    }

    public Path ensureStorageDirectory()
    {
        Path dir = FileUtils.getConfigDirectory().resolve(Reference.MOD_ID).resolve("data");

        if (!Files.exists(dir))
        {
            FileUtils.createDirectoriesIfMissing(dir);
        }

        return dir;
    }

    public void onWorldOrDimensionLoaded(Minecraft mc, ClientLevel level)
    {
        this.currentContextId = resolveContextId(mc);
        this.currentDimensionId = WorldUtils.getDimensionId(level);
        this.editingBlacklistId = null;
        this.remoteDimensionCache.clear();
        this.autoDimensionView = true;
        this.viewingDimensionId = null;
        this.viewingWarehouseId = null;
        this.loadCurrentDimensionData();
    }

    public void clearInMemoryState()
    {
        this.warehouses.clear();
        this.containerCache.clear();
        this.remoteDimensionCache.clear();
        this.activeWarehouseId = null;
        this.editingBlacklistId = null;
        this.currentContextId = null;
        this.currentDimensionId = null;
        this.dimensionDataLoaded = false;
        this.autoDimensionView = true;
        this.viewingDimensionId = null;
        this.viewingWarehouseId = null;
    }

    public List<WarehouseRegion> getWarehouses()
    {
        return Collections.unmodifiableList(this.warehouses);
    }

    @Nullable
    public WarehouseRegion getActiveWarehouse()
    {
        if (this.activeWarehouseId != null)
        {
            for (WarehouseRegion region : this.warehouses)
            {
                if (region.getId().equals(this.activeWarehouseId))
                {
                    return region;
                }
            }
        }

        if (!this.warehouses.isEmpty())
        {
            WarehouseRegion first = this.warehouses.get(0);
            this.activeWarehouseId = first.getId();
            return first;
        }

        return null;
    }

    public void setActiveWarehouse(@Nullable String id)
    {
        this.activeWarehouseId = id;
        this.editingBlacklistId = null;
        this.saveCurrentDimensionData();
    }

    public void cycleActiveWarehouse()
    {
        if (this.warehouses.size() <= 1)
        {
            return;
        }

        int currentIdx = 0;

        for (int i = 0; i < this.warehouses.size(); ++i)
        {
            if (this.warehouses.get(i).getId().equals(this.activeWarehouseId))
            {
                currentIdx = i;
                break;
            }
        }

        int nextIdx = (currentIdx + 1) % this.warehouses.size();
        this.activeWarehouseId = this.warehouses.get(nextIdx).getId();
        this.editingBlacklistId = null;
        this.saveCurrentDimensionData();
    }

    public WarehouseRegion getOrCreateActiveWarehouse()
    {
        WarehouseRegion active = this.getActiveWarehouse();

        if (active == null)
        {
            String defaultName = StringUtils.translate("warehouse_summary.default_warehouse_name", this.warehouses.size() + 1);
            active = new WarehouseRegion(defaultName);
            this.warehouses.add(active);
            this.activeWarehouseId = active.getId();
        }

        return active;
    }

    public WarehouseRegion createNewWarehouse(@Nullable String name)
    {
        String finalName = (name == null || name.isBlank())
                ? StringUtils.translate("warehouse_summary.default_warehouse_name", this.warehouses.size() + 1)
                : name.trim();
        WarehouseRegion region = new WarehouseRegion(finalName);
        this.warehouses.add(region);
        this.activeWarehouseId = region.getId();
        this.editingBlacklistId = null;
        this.saveCurrentDimensionData();
        return region;
    }

    public WarehouseRegion createNewWarehouseAt(BlockPos center)
    {
        String name = StringUtils.translate("warehouse_summary.default_warehouse_name", this.warehouses.size() + 1);
        WarehouseRegion region = new WarehouseRegion(name);
        region.setCorner1(center.offset(-8, -2, -8));
        region.setCorner2(center.offset(8, 6, 8));
        region.setSelectedCorner(SelectedCorner.CORNER_2);
        this.warehouses.add(region);
        this.activeWarehouseId = region.getId();
        this.editingBlacklistId = null;
        this.saveCurrentDimensionData();
        return region;
    }

    public boolean renameActiveWarehouse(String newName)
    {
        WarehouseRegion active = this.getActiveWarehouse();

        if (active == null || newName == null || newName.isBlank())
        {
            return false;
        }

        active.setName(newName.trim());
        this.saveCurrentDimensionData();
        return true;
    }

    public boolean deleteActiveWarehouse()
    {
        WarehouseRegion active = this.getActiveWarehouse();

        if (active == null)
        {
            return false;
        }

        this.warehouses.removeIf(r -> r.getId().equals(active.getId()));
        this.activeWarehouseId = this.warehouses.isEmpty() ? null : this.warehouses.get(0).getId();
        this.editingBlacklistId = null;
        this.saveCurrentDimensionData();
        return true;
    }

    // -------------------------------------------------------------------------
    // Multi-Dimension Browsing, Auto Mode & Cross-Dimension Operations
    // -------------------------------------------------------------------------

    public static String toDimensionStorageId(@Nullable String dimensionLocation)
    {
        if (dimensionLocation == null || dimensionLocation.isBlank())
        {
            return "minecraft_overworld";
        }

        String trimmed = dimensionLocation.trim();

        if (!trimmed.contains(":") && !trimmed.contains("_"))
        {
            trimmed = "minecraft:" + trimmed;
        }

        return sanitizeFileName(trimmed);
    }

    public static String toDimensionLocation(@Nullable String storageId)
    {
        if (storageId == null || storageId.isBlank())
        {
            return "minecraft:overworld";
        }

        if (storageId.contains(":"))
        {
            return storageId;
        }

        if (storageId.equals("minecraft_overworld"))
        {
            return "minecraft:overworld";
        }

        if (storageId.equals("minecraft_the_nether"))
        {
            return "minecraft:the_nether";
        }

        if (storageId.equals("minecraft_the_end"))
        {
            return "minecraft:the_end";
        }

        int underscore = storageId.indexOf('_');

        if (underscore > 0 && underscore < storageId.length() - 1)
        {
            return storageId.substring(0, underscore) + ":" + storageId.substring(underscore + 1);
        }

        return "minecraft:" + storageId;
    }

    public static String getDimensionDisplayName(@Nullable String storageId)
    {
        if (storageId == null || storageId.isBlank())
        {
            return StringUtils.translate("warehouse_summary.dimension.overworld");
        }

        return switch (storageId)
        {
            case "minecraft_overworld"  -> StringUtils.translate("warehouse_summary.dimension.overworld");
            case "minecraft_the_nether" -> StringUtils.translate("warehouse_summary.dimension.the_nether");
            case "minecraft_the_end"    -> StringUtils.translate("warehouse_summary.dimension.the_end");
            default -> toDimensionLocation(storageId);
        };
    }

    public String getCurrentDimensionId()
    {
        if (this.currentDimensionId == null)
        {
            Minecraft mc = Minecraft.getInstance();

            if (mc.level != null)
            {
                this.currentDimensionId = WorldUtils.getDimensionId(mc.level);
            }
        }

        return this.currentDimensionId != null ? this.currentDimensionId : "minecraft_overworld";
    }

    public boolean isAutoDimensionView()
    {
        return this.autoDimensionView;
    }

    public void setAutoDimensionView()
    {
        this.autoDimensionView = true;
        this.viewingDimensionId = null;
        this.viewingWarehouseId = null;
    }

    public String getEffectiveViewingDimensionId()
    {
        if (this.autoDimensionView || this.viewingDimensionId == null || this.viewingDimensionId.isBlank())
        {
            return this.getCurrentDimensionId();
        }

        return this.viewingDimensionId;
    }

    public boolean isViewingCurrentDimension()
    {
        return this.getEffectiveViewingDimensionId().equals(this.getCurrentDimensionId());
    }

    public List<String> getAvailableDimensionIds()
    {
        Set<String> dims = new LinkedHashSet<>();
        String current = this.getCurrentDimensionId();

        dims.add("minecraft_overworld");
        dims.add("minecraft_the_nether");
        dims.add("minecraft_the_end");
        dims.add(current);

        Path contextDir = this.getCurrentContextDirectory();

        if (contextDir != null && Files.isDirectory(contextDir))
        {
            try (Stream<Path> stream = Files.list(contextDir))
            {
                stream.filter(Files::isRegularFile)
                        .map(p -> p.getFileName().toString())
                        .filter(name -> name.endsWith(".json") && !name.endsWith(".tmp"))
                        .map(name -> name.substring(0, name.length() - ".json".length()))
                        .sorted()
                        .forEach(dims::add);
            }
            catch (IOException e)
            {
                WarehouseSummary.LOGGER.warn("Failed to list dimension files in {}", contextDir.toAbsolutePath(), e);
            }
        }

        return new ArrayList<>(dims);
    }

    public List<WarehouseRegion> getWarehousesForDimension(String dimId)
    {
        if (dimId.equals(this.getCurrentDimensionId()))
        {
            return Collections.unmodifiableList(this.warehouses);
        }

        DimensionStore store = this.getOrLoadRemoteDimensionStore(dimId);
        return Collections.unmodifiableList(store.warehouses);
    }

    public Map<BlockPos, ContainerSnapshot> getCachedSnapshotsForDimension(String dimId)
    {
        if (dimId.equals(this.getCurrentDimensionId()))
        {
            return Collections.unmodifiableMap(this.containerCache);
        }

        DimensionStore store = this.getOrLoadRemoteDimensionStore(dimId);
        return Collections.unmodifiableMap(store.containerCache);
    }

    public int countCachedContainersInRegion(String dimId, WarehouseRegion region)
    {
        if (region == null || !region.isComplete())
        {
            return 0;
        }

        Map<BlockPos, ContainerSnapshot> snapshots = this.getCachedSnapshotsForDimension(dimId);
        int count = 0;

        for (BlockPos pos : snapshots.keySet())
        {
            if (region.contains(pos) && !region.isPosBlacklisted(pos))
            {
                ++count;
            }
        }

        return count;
    }

    @Nullable
    public WarehouseRegion getViewingWarehouse()
    {
        if (this.isViewingCurrentDimension())
        {
            return this.getActiveWarehouse();
        }

        String dimId = this.getEffectiveViewingDimensionId();
        DimensionStore store = this.getOrLoadRemoteDimensionStore(dimId);

        if (this.viewingWarehouseId != null)
        {
            for (WarehouseRegion region : store.warehouses)
            {
                if (region.getId().equals(this.viewingWarehouseId))
                {
                    return region;
                }
            }
        }

        if (store.activeWarehouseId != null)
        {
            for (WarehouseRegion region : store.warehouses)
            {
                if (region.getId().equals(store.activeWarehouseId))
                {
                    this.viewingWarehouseId = region.getId();
                    return region;
                }
            }
        }

        if (!store.warehouses.isEmpty())
        {
            WarehouseRegion first = store.warehouses.get(0);
            this.viewingWarehouseId = first.getId();
            return first;
        }

        return null;
    }

    public void selectWarehouseForViewing(String dimId, String warehouseId, boolean useAutoMode)
    {
        if (dimId.equals(this.getCurrentDimensionId()))
        {
            this.activeWarehouseId = warehouseId;
            this.editingBlacklistId = null;
            this.autoDimensionView = useAutoMode;
            this.viewingDimensionId = useAutoMode ? null : dimId;
            this.viewingWarehouseId = null;
            this.saveCurrentDimensionData();
            WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
            ActiveContainerProber.getInstance().requestImmediateSingleplayerScan();
        }
        else
        {
            DimensionStore store = this.getOrLoadRemoteDimensionStore(dimId);
            store.activeWarehouseId = warehouseId;
            this.autoDimensionView = false;
            this.viewingDimensionId = dimId;
            this.viewingWarehouseId = warehouseId;
            this.saveRemoteDimensionStore(dimId, store);
        }
    }

    public WarehouseRegion createNewWarehouseInDimension(String dimId, @Nullable String name)
    {
        if (dimId.equals(this.getCurrentDimensionId()))
        {
            return this.createNewWarehouse(name);
        }

        DimensionStore store = this.getOrLoadRemoteDimensionStore(dimId);
        String finalName = (name == null || name.isBlank())
                ? StringUtils.translate("warehouse_summary.default_warehouse_name", store.warehouses.size() + 1)
                : name.trim();
        WarehouseRegion region = new WarehouseRegion(finalName);
        store.warehouses.add(region);
        store.activeWarehouseId = region.getId();
        this.saveRemoteDimensionStore(dimId, store);
        return region;
    }

    public boolean renameWarehouseInDimension(String dimId, String warehouseId, String newName)
    {
        if (newName == null || newName.isBlank())
        {
            return false;
        }

        if (dimId.equals(this.getCurrentDimensionId()))
        {
            for (WarehouseRegion region : this.warehouses)
            {
                if (region.getId().equals(warehouseId))
                {
                    region.setName(newName.trim());
                    this.saveCurrentDimensionData();
                    return true;
                }
            }

            return false;
        }

        DimensionStore store = this.getOrLoadRemoteDimensionStore(dimId);

        for (WarehouseRegion region : store.warehouses)
        {
            if (region.getId().equals(warehouseId))
            {
                region.setName(newName.trim());
                this.saveRemoteDimensionStore(dimId, store);
                return true;
            }
        }

        return false;
    }

    public boolean deleteWarehouseInDimension(String dimId, String warehouseId)
    {
        if (dimId.equals(this.getCurrentDimensionId()))
        {
            boolean removed = this.warehouses.removeIf(r -> r.getId().equals(warehouseId));

            if (removed)
            {
                if (warehouseId.equals(this.activeWarehouseId))
                {
                    this.activeWarehouseId = this.warehouses.isEmpty() ? null : this.warehouses.get(0).getId();
                    this.editingBlacklistId = null;
                }

                this.saveCurrentDimensionData();
                WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
            }

            return removed;
        }

        DimensionStore store = this.getOrLoadRemoteDimensionStore(dimId);
        boolean removed = store.warehouses.removeIf(r -> r.getId().equals(warehouseId));

        if (removed)
        {
            if (warehouseId.equals(store.activeWarehouseId))
            {
                store.activeWarehouseId = store.warehouses.isEmpty() ? null : store.warehouses.get(0).getId();
            }

            if (warehouseId.equals(this.viewingWarehouseId) && dimId.equals(this.viewingDimensionId))
            {
                this.viewingWarehouseId = store.activeWarehouseId;
            }

            this.saveRemoteDimensionStore(dimId, store);
        }

        return removed;
    }

    @Nullable
    public WarehouseRegion findWarehouseByName(@Nullable String name)
    {
        return this.findWarehouseByNameInDimension(this.getCurrentDimensionId(), name);
    }

    @Nullable
    public WarehouseRegion findWarehouseByNameInDimension(String dimId, @Nullable String name)
    {
        if (name == null || name.isBlank())
        {
            return null;
        }

        String normalized = name.trim();
        List<WarehouseRegion> list = this.getWarehousesForDimension(dimId);

        for (WarehouseRegion region : list)
        {
            if (region.getName().equalsIgnoreCase(normalized))
            {
                return region;
            }
        }

        return null;
    }

    public WarehouseRegion importSharedWarehouse(SharedWarehousePayload payload, boolean overwriteExisting)
    {
        String targetDimId = toDimensionStorageId(payload.dimensionLocation());

        if (targetDimId.equals(this.getCurrentDimensionId()))
        {
            WarehouseRegion target = overwriteExisting ? this.findWarehouseByNameInDimension(targetDimId, payload.name()) : null;

            if (target != null)
            {
                target.setCorner1(payload.corner1());
                target.setCorner2(payload.corner2());
                target.setSelectedCorner(SelectedCorner.CORNER_2);
                target.clearBlacklistRegions();
            }
            else
            {
                String uniqueName = this.resolveUniqueWarehouseNameInDimension(targetDimId, payload.name());
                target = new WarehouseRegion(uniqueName);
                target.setCorner1(payload.corner1());
                target.setCorner2(payload.corner2());
                target.setSelectedCorner(SelectedCorner.CORNER_2);
                this.warehouses.add(target);
            }

            for (SharedBlacklistEntry entry : payload.blacklists())
            {
                ExclusionBox box = new ExclusionBox(entry.name());
                box.setCorner1(entry.corner1());
                box.setCorner2(entry.corner2());
                box.setSelectedCorner(SelectedCorner.CORNER_2);
                target.addBlacklistRegion(box);
                this.pruneCacheInsideBlacklist(box);
            }

            this.activeWarehouseId = target.getId();
            this.editingBlacklistId = null;
            this.saveCurrentDimensionData();
            WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
            ActiveContainerProber.getInstance().requestImmediateSingleplayerScan();
            return target;
        }

        // Cross-dimension auto-import: store directly into the share code's target dimension file
        DimensionStore store = this.getOrLoadRemoteDimensionStore(targetDimId);
        WarehouseRegion target = overwriteExisting ? this.findWarehouseByNameInDimension(targetDimId, payload.name()) : null;

        if (target != null)
        {
            target.setCorner1(payload.corner1());
            target.setCorner2(payload.corner2());
            target.setSelectedCorner(SelectedCorner.CORNER_2);
            target.clearBlacklistRegions();
        }
        else
        {
            String uniqueName = this.resolveUniqueWarehouseNameInDimension(targetDimId, payload.name());
            target = new WarehouseRegion(uniqueName);
            target.setCorner1(payload.corner1());
            target.setCorner2(payload.corner2());
            target.setSelectedCorner(SelectedCorner.CORNER_2);
            store.warehouses.add(target);
        }

        for (SharedBlacklistEntry entry : payload.blacklists())
        {
            ExclusionBox box = new ExclusionBox(entry.name());
            box.setCorner1(entry.corner1());
            box.setCorner2(entry.corner2());
            box.setSelectedCorner(SelectedCorner.CORNER_2);
            target.addBlacklistRegion(box);
            pruneCacheInsideBlacklistMap(store.containerCache, box);
        }

        store.activeWarehouseId = target.getId();
        this.saveRemoteDimensionStore(targetDimId, store);
        return target;
    }

    private String resolveUniqueWarehouseNameInDimension(String dimId, String baseName)
    {
        String trimmed = baseName.trim();

        if (this.findWarehouseByNameInDimension(dimId, trimmed) == null)
        {
            return trimmed;
        }

        for (int index = 2; index < 1000; ++index)
        {
            String candidate = trimmed + " (" + index + ")";

            if (this.findWarehouseByNameInDimension(dimId, candidate) == null)
            {
                return candidate;
            }
        }

        return trimmed + " (" + System.currentTimeMillis() + ")";
    }

    private static int pruneCacheInsideBlacklistMap(Map<BlockPos, ContainerSnapshot> cache, ExclusionBox box)
    {
        if (!box.isComplete() || cache.isEmpty())
        {
            return 0;
        }

        List<BlockPos> toRemove = new ArrayList<>();

        for (BlockPos pos : cache.keySet())
        {
            if (box.contains(pos))
            {
                toRemove.add(pos);
            }
        }

        for (BlockPos pos : toRemove)
        {
            cache.remove(pos);
        }

        return toRemove.size();
    }

    // -------------------------------------------------------------------------
    // Blacklist (Exclusion) Regions Management
    // -------------------------------------------------------------------------

    @Nullable
    public ExclusionBox getEditingBlacklist()
    {
        WarehouseRegion active = this.getActiveWarehouse();

        if (active == null || this.editingBlacklistId == null)
        {
            return null;
        }

        ExclusionBox box = active.getBlacklistRegionById(this.editingBlacklistId);

        if (box == null)
        {
            this.editingBlacklistId = null;
        }

        return box;
    }

    public boolean isEditingBlacklist()
    {
        return this.getEditingBlacklist() != null;
    }

    public void setEditingBlacklistId(@Nullable String blacklistId)
    {
        if (blacklistId == null)
        {
            this.editingBlacklistId = null;
            return;
        }

        WarehouseRegion active = this.getActiveWarehouse();

        if (active != null && active.getBlacklistRegionById(blacklistId) != null)
        {
            this.editingBlacklistId = blacklistId;
        }
        else
        {
            this.editingBlacklistId = null;
        }
    }

    public void stopEditingBlacklist()
    {
        this.editingBlacklistId = null;
    }

    @Nullable
    public ExclusionBox createBlacklistInActiveWarehouse(@Nullable String name, boolean startEditing)
    {
        WarehouseRegion active = this.getActiveWarehouse();

        if (active == null)
        {
            return null;
        }

        String finalName = (name == null || name.isBlank())
                ? StringUtils.translate("warehouse_summary.default_blacklist_name", active.getBlacklistRegions().size() + 1)
                : name.trim();
        ExclusionBox box = new ExclusionBox(finalName);
        active.addBlacklistRegion(box);

        if (startEditing)
        {
            this.editingBlacklistId = box.getId();
        }

        this.saveCurrentDimensionData();
        return box;
    }

    public boolean renameBlacklistInActiveWarehouse(String blacklistId, String newName)
    {
        WarehouseRegion active = this.getActiveWarehouse();

        if (active == null || newName == null || newName.isBlank())
        {
            return false;
        }

        ExclusionBox box = active.getBlacklistRegionById(blacklistId);

        if (box == null)
        {
            return false;
        }

        box.setName(newName.trim());
        this.saveCurrentDimensionData();
        return true;
    }

    public boolean deleteBlacklistInActiveWarehouse(String blacklistId)
    {
        WarehouseRegion active = this.getActiveWarehouse();

        if (active == null)
        {
            return false;
        }

        boolean removed = active.removeBlacklistRegion(blacklistId);

        if (removed)
        {
            if (blacklistId.equals(this.editingBlacklistId))
            {
                this.editingBlacklistId = null;
            }

            this.saveCurrentDimensionData();
            WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
        }

        return removed;
    }

    public boolean isPosInActiveBlacklist(@Nullable BlockPos pos)
    {
        WarehouseRegion active = this.getActiveWarehouse();
        return active != null && active.isPosBlacklisted(pos);
    }

    private int pruneCacheInsideBlacklist(ExclusionBox box)
    {
        if (!box.isComplete())
        {
            return 0;
        }

        List<BlockPos> toRemove = new ArrayList<>();

        for (BlockPos pos : this.containerCache.keySet())
        {
            if (box.contains(pos))
            {
                toRemove.add(pos);
            }
        }

        for (BlockPos pos : toRemove)
        {
            this.containerCache.remove(pos);
        }

        return toRemove.size();
    }

    // -------------------------------------------------------------------------
    // Corner Selection & Alt + Scroll Nudge (Litematica Style)
    // -------------------------------------------------------------------------

    public void setActiveCorner1(BlockPos pos)
    {
        ExclusionBox blacklist = this.getEditingBlacklist();

        if (blacklist != null)
        {
            BlockPos other = blacklist.getCorner2();

            if (other != null && exceedsMaxAxis(pos, other))
            {
                int limit = Configs.Generic.MAX_SELECTION_AXIS_SIZE.getIntegerValue();
                InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.selection_too_large", limit);
                return;
            }

            blacklist.setCorner1(pos);
            blacklist.setSelectedCorner(SelectedCorner.CORNER_1);
            int pruned = this.pruneCacheInsideBlacklist(blacklist);
            this.saveCurrentDimensionData();
            WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();

            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.blacklist_corner1_set",
                    blacklist.getName(), pos.getX(), pos.getY(), pos.getZ());

            if (pruned > 0)
            {
                InfoUtils.showGuiOrInGameMessage(MessageType.INFO, "warehouse_summary.message.blacklist_pruned_cache", pruned);
            }
            return;
        }

        WarehouseRegion active = this.getOrCreateActiveWarehouse();
        BlockPos other = active.getCorner2();

        if (other != null && exceedsMaxAxis(pos, other))
        {
            int limit = Configs.Generic.MAX_SELECTION_AXIS_SIZE.getIntegerValue();
            InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.selection_too_large", limit);
            return;
        }

        active.setCorner1(pos);
        active.setSelectedCorner(SelectedCorner.CORNER_1);
        this.saveCurrentDimensionData();
        WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
        InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.corner1_set",
                active.getName(), pos.getX(), pos.getY(), pos.getZ());
    }

    public void setActiveCorner2(BlockPos pos)
    {
        ExclusionBox blacklist = this.getEditingBlacklist();

        if (blacklist != null)
        {
            BlockPos other = blacklist.getCorner1();

            if (other != null && exceedsMaxAxis(other, pos))
            {
                int limit = Configs.Generic.MAX_SELECTION_AXIS_SIZE.getIntegerValue();
                InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.selection_too_large", limit);
                return;
            }

            blacklist.setCorner2(pos);
            blacklist.setSelectedCorner(SelectedCorner.CORNER_2);
            int pruned = this.pruneCacheInsideBlacklist(blacklist);
            this.saveCurrentDimensionData();
            WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();

            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.blacklist_corner2_set",
                    blacklist.getName(), pos.getX(), pos.getY(), pos.getZ());

            if (pruned > 0)
            {
                InfoUtils.showGuiOrInGameMessage(MessageType.INFO, "warehouse_summary.message.blacklist_pruned_cache", pruned);
            }
            return;
        }

        WarehouseRegion active = this.getOrCreateActiveWarehouse();
        BlockPos other = active.getCorner1();

        if (other != null && exceedsMaxAxis(other, pos))
        {
            int limit = Configs.Generic.MAX_SELECTION_AXIS_SIZE.getIntegerValue();
            InfoUtils.showGuiOrInGameMessage(MessageType.ERROR, "warehouse_summary.message.selection_too_large", limit);
            return;
        }

        active.setCorner2(pos);
        active.setSelectedCorner(SelectedCorner.CORNER_2);
        this.saveCurrentDimensionData();
        WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();
        InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.corner2_set",
                active.getName(), pos.getX(), pos.getY(), pos.getZ());
    }

    public boolean nudgeSelectedCorner(Direction direction, int amount)
    {
        if (amount == 0)
        {
            return false;
        }

        ExclusionBox blacklist = this.getEditingBlacklist();

        if (blacklist != null)
        {
            SelectedCorner selected = resolveEffectiveSelectedCorner(blacklist.getSelectedCorner(), blacklist.getCorner1(), blacklist.getCorner2());

            if (selected == SelectedCorner.NONE)
            {
                return false;
            }

            BlockPos current = (selected == SelectedCorner.CORNER_1) ? blacklist.getCorner1() : blacklist.getCorner2();
            BlockPos other = (selected == SelectedCorner.CORNER_1) ? blacklist.getCorner2() : blacklist.getCorner1();

            if (current == null)
            {
                return false;
            }

            BlockPos moved = current.relative(direction, amount).immutable();

            if (other != null && exceedsMaxAxis(moved, other))
            {
                int limit = Configs.Generic.MAX_SELECTION_AXIS_SIZE.getIntegerValue();
                InfoUtils.printActionbarMessage("warehouse_summary.message.selection_too_large_actionbar", String.valueOf(limit));
                return true;
            }

            if (selected == SelectedCorner.CORNER_1)
            {
                blacklist.setCorner1(moved);
            }
            else
            {
                blacklist.setCorner2(moved);
            }

            blacklist.setSelectedCorner(selected);
            this.pruneCacheInsideBlacklist(blacklist);
            this.saveCurrentDimensionData();
            WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();

            String cornerNum = selected == SelectedCorner.CORNER_1 ? "1" : "2";
            String sizeStr = blacklist.isComplete()
                    ? (blacklist.getSizeX() + "x" + blacklist.getSizeY() + "x" + blacklist.getSizeZ())
                    : "-";
            InfoUtils.printActionbarMessage("warehouse_summary.message.blacklist_corner_nudged",
                    blacklist.getName(), cornerNum,
                    String.valueOf(moved.getX()), String.valueOf(moved.getY()), String.valueOf(moved.getZ()),
                    sizeStr);
            return true;
        }

        WarehouseRegion active = this.getActiveWarehouse();

        if (active == null)
        {
            return false;
        }

        SelectedCorner selected = resolveEffectiveSelectedCorner(active.getSelectedCorner(), active.getCorner1(), active.getCorner2());

        if (selected == SelectedCorner.NONE)
        {
            return false;
        }

        BlockPos current = (selected == SelectedCorner.CORNER_1) ? active.getCorner1() : active.getCorner2();
        BlockPos other = (selected == SelectedCorner.CORNER_1) ? active.getCorner2() : active.getCorner1();

        if (current == null)
        {
            return false;
        }

        BlockPos moved = current.relative(direction, amount).immutable();

        if (other != null && exceedsMaxAxis(moved, other))
        {
            int limit = Configs.Generic.MAX_SELECTION_AXIS_SIZE.getIntegerValue();
            InfoUtils.printActionbarMessage("warehouse_summary.message.selection_too_large_actionbar", String.valueOf(limit));
            return true;
        }

        if (selected == SelectedCorner.CORNER_1)
        {
            active.setCorner1(moved);
        }
        else
        {
            active.setCorner2(moved);
        }

        active.setSelectedCorner(selected);
        this.saveCurrentDimensionData();
        WarehouseOverlayRenderer.getInstance().forceRefreshUnscannedCache();

        String cornerNum = selected == SelectedCorner.CORNER_1 ? "1" : "2";
        String sizeStr = active.isComplete()
                ? (active.getSizeX() + "x" + active.getSizeY() + "x" + active.getSizeZ())
                : "-";
        InfoUtils.printActionbarMessage("warehouse_summary.message.corner_nudged",
                active.getName(), cornerNum,
                String.valueOf(moved.getX()), String.valueOf(moved.getY()), String.valueOf(moved.getZ()),
                sizeStr);
        return true;
    }

    private static SelectedCorner resolveEffectiveSelectedCorner(SelectedCorner selected,
                                                                 @Nullable BlockPos c1,
                                                                 @Nullable BlockPos c2)
    {
        if (selected == SelectedCorner.CORNER_1 && c1 != null)
        {
            return SelectedCorner.CORNER_1;
        }

        if (selected == SelectedCorner.CORNER_2 && c2 != null)
        {
            return SelectedCorner.CORNER_2;
        }

        if (c2 != null)
        {
            return SelectedCorner.CORNER_2;
        }

        if (c1 != null)
        {
            return SelectedCorner.CORNER_1;
        }

        return SelectedCorner.NONE;
    }

    private static boolean exceedsMaxAxis(BlockPos p1, BlockPos p2)
    {
        int maxAxis = Configs.Generic.MAX_SELECTION_AXIS_SIZE.getIntegerValue();
        int dx = Math.abs(p1.getX() - p2.getX()) + 1;
        int dy = Math.abs(p1.getY() - p2.getY()) + 1;
        int dz = Math.abs(p1.getZ() - p2.getZ()) + 1;
        return dx > maxAxis || dy > maxAxis || dz > maxAxis;
    }

    // -------------------------------------------------------------------------
    // Container Snapshot Cache
    // -------------------------------------------------------------------------

    public void putContainerSnapshot(ContainerSnapshot snapshot, boolean saveImmediately)
    {
        this.containerCache.put(snapshot.getPos(), snapshot);

        if (saveImmediately)
        {
            this.saveCurrentDimensionData();
        }
    }

    public void removeContainerSnapshots(Collection<BlockPos> positions, boolean saveImmediately)
    {
        boolean modified = false;

        for (BlockPos pos : positions)
        {
            if (this.containerCache.remove(pos) != null)
            {
                modified = true;
            }
        }

        if (modified && saveImmediately)
        {
            this.saveCurrentDimensionData();
        }
    }

    public int clearCacheForActiveWarehouse()
    {
        WarehouseRegion active = this.getActiveWarehouse();

        if (active == null || !active.isComplete())
        {
            return 0;
        }

        List<BlockPos> toRemove = new ArrayList<>();

        for (BlockPos pos : this.containerCache.keySet())
        {
            if (active.contains(pos))
            {
                toRemove.add(pos);
            }
        }

        for (BlockPos pos : toRemove)
        {
            this.containerCache.remove(pos);
        }

        if (!toRemove.isEmpty())
        {
            this.saveCurrentDimensionData();
        }

        return toRemove.size();
    }

    @Nullable
    public ContainerSnapshot getSnapshot(BlockPos pos)
    {
        return this.containerCache.get(pos);
    }

    public Map<BlockPos, ContainerSnapshot> getAllCachedSnapshots()
    {
        return Collections.unmodifiableMap(this.containerCache);
    }

    // -------------------------------------------------------------------------
    // Persistence (Atomic Save + Load Guard against Empty Overwrite)
    // -------------------------------------------------------------------------

    @Nullable
    private Path getCurrentContextDirectory()
    {
        if (this.currentContextId == null)
        {
            Minecraft mc = Minecraft.getInstance();

            if (mc.level == null)
            {
                return null;
            }

            this.currentContextId = resolveContextId(mc);
        }

        Path contextDir = this.ensureStorageDirectory().resolve(this.currentContextId);

        if (!Files.exists(contextDir))
        {
            FileUtils.createDirectoriesIfMissing(contextDir);
        }

        return contextDir;
    }

    @Nullable
    private Path getDimensionFile(String dimId)
    {
        Path contextDir = this.getCurrentContextDirectory();
        return contextDir != null ? contextDir.resolve(sanitizeFileName(dimId) + ".json") : null;
    }

    @Nullable
    private Path getCurrentDimensionFile()
    {
        if (this.currentContextId == null || this.currentDimensionId == null)
        {
            Minecraft mc = Minecraft.getInstance();

            if (mc.level == null)
            {
                return null;
            }

            this.currentContextId = resolveContextId(mc);
            this.currentDimensionId = WorldUtils.getDimensionId(mc.level);
        }

        return this.getDimensionFile(this.currentDimensionId);
    }

    private DimensionStore getOrLoadRemoteDimensionStore(String dimId)
    {
        DimensionStore cached = this.remoteDimensionCache.get(dimId);

        if (cached != null)
        {
            return cached;
        }

        DimensionStore store = new DimensionStore();
        Path file = this.getDimensionFile(dimId);

        if (file != null && Files.exists(file) && Files.isReadable(file))
        {
            JsonElement element = JsonUtils.parseJsonFile(file);

            if (element != null && element.isJsonObject())
            {
                populateStoreFromJson(element.getAsJsonObject(), store);
            }
        }

        this.remoteDimensionCache.put(dimId, store);
        return store;
    }

    private void saveRemoteDimensionStore(String dimId, DimensionStore store)
    {
        Path file = this.getDimensionFile(dimId);

        if (file == null)
        {
            return;
        }

        JsonObject root = serializeStoreToJson(store.activeWarehouseId, store.warehouses, store.containerCache);
        writeJsonAtomically(root, file);
    }

    private static void populateStoreFromJson(JsonObject root, DimensionStore store)
    {
        if (root.has("activeWarehouseId") && root.get("activeWarehouseId").isJsonPrimitive())
        {
            store.activeWarehouseId = root.get("activeWarehouseId").getAsString();
        }

        if (root.has("warehouses") && root.get("warehouses").isJsonArray())
        {
            for (JsonElement el : root.getAsJsonArray("warehouses"))
            {
                if (el.isJsonObject())
                {
                    WarehouseRegion region = WarehouseRegion.fromJson(el.getAsJsonObject());

                    if (region != null)
                    {
                        store.warehouses.add(region);
                    }
                }
            }
        }

        if (root.has("containers") && root.get("containers").isJsonArray())
        {
            for (JsonElement el : root.getAsJsonArray("containers"))
            {
                if (el.isJsonObject())
                {
                    ContainerSnapshot snapshot = ContainerSnapshot.fromJson(el.getAsJsonObject());

                    if (snapshot != null)
                    {
                        store.containerCache.put(snapshot.getPos(), snapshot);
                    }
                }
            }
        }
    }

    private static JsonObject serializeStoreToJson(@Nullable String activeId,
                                                   List<WarehouseRegion> warehouseList,
                                                   Map<BlockPos, ContainerSnapshot> cacheMap)
    {
        JsonObject root = new JsonObject();
        root.addProperty("version", DATA_VERSION);

        if (activeId != null)
        {
            root.addProperty("activeWarehouseId", activeId);
        }

        JsonArray warehousesArr = new JsonArray();

        for (WarehouseRegion region : warehouseList)
        {
            warehousesArr.add(region.toJson());
        }

        root.add("warehouses", warehousesArr);

        JsonArray containersArr = new JsonArray();

        for (ContainerSnapshot snapshot : cacheMap.values())
        {
            containersArr.add(snapshot.toJson());
        }

        root.add("containers", containersArr);
        return root;
    }

    public void loadCurrentDimensionData()
    {
        this.warehouses.clear();
        this.containerCache.clear();
        this.activeWarehouseId = null;
        this.editingBlacklistId = null;

        Path file = this.getCurrentDimensionFile();

        if (file == null)
        {
            this.dimensionDataLoaded = false;
            return;
        }

        if (!Files.exists(file) || !Files.isReadable(file))
        {
            this.dimensionDataLoaded = true;
            return;
        }

        JsonElement element = JsonUtils.parseJsonFile(file);

        if (element == null || !element.isJsonObject())
        {
            WarehouseSummary.LOGGER.warn("Failed to parse warehouse data file {}; keeping empty in-memory state", file.toAbsolutePath());
            this.dimensionDataLoaded = true;
            return;
        }

        JsonObject root = element.getAsJsonObject();

        if (root.has("activeWarehouseId") && root.get("activeWarehouseId").isJsonPrimitive())
        {
            this.activeWarehouseId = root.get("activeWarehouseId").getAsString();
        }

        if (root.has("warehouses") && root.get("warehouses").isJsonArray())
        {
            for (JsonElement el : root.getAsJsonArray("warehouses"))
            {
                if (el.isJsonObject())
                {
                    WarehouseRegion region = WarehouseRegion.fromJson(el.getAsJsonObject());

                    if (region != null)
                    {
                        this.warehouses.add(region);
                    }
                }
            }
        }

        if (root.has("containers") && root.get("containers").isJsonArray())
        {
            for (JsonElement el : root.getAsJsonArray("containers"))
            {
                if (el.isJsonObject())
                {
                    ContainerSnapshot snapshot = ContainerSnapshot.fromJson(el.getAsJsonObject());

                    if (snapshot != null)
                    {
                        this.containerCache.put(snapshot.getPos(), snapshot);
                    }
                }
            }
        }

        this.dimensionDataLoaded = true;
        WarehouseSummary.debugLog("Loaded {} warehouses and {} cached containers from {}",
                this.warehouses.size(), this.containerCache.size(), file.toAbsolutePath());
    }

    public void saveCurrentDimensionData()
    {
        if (!this.dimensionDataLoaded)
        {
            return;
        }

        Path file = this.getCurrentDimensionFile();

        if (file == null)
        {
            return;
        }

        JsonObject root = serializeStoreToJson(this.activeWarehouseId, this.warehouses, this.containerCache);
        writeJsonAtomically(root, file);
    }

    private static final class DimensionStore
    {
        @Nullable String activeWarehouseId;
        final List<WarehouseRegion> warehouses = new ArrayList<>();
        final Map<BlockPos, ContainerSnapshot> containerCache = new LinkedHashMap<>();
    }

    private static void writeJsonAtomically(JsonObject root, Path targetFile)
    {
        Path tempFile = targetFile.resolveSibling(targetFile.getFileName().toString() + ".tmp");

        try
        {
            Files.writeString(tempFile, JsonUtils.GSON.toJson(root), StandardCharsets.UTF_8);

            try
            {
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            catch (AtomicMoveNotSupportedException e)
            {
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        catch (IOException e)
        {
            WarehouseSummary.LOGGER.error("Failed to save warehouse data to {}", targetFile.toAbsolutePath(), e);
        }
    }

    private static String resolveContextId(Minecraft mc)
    {
        ServerData serverData = mc.getCurrentServer();

        if (serverData != null && serverData.ip != null && !serverData.ip.isEmpty())
        {
            return "server_" + sanitizeFileName(serverData.ip.toLowerCase(Locale.ROOT));
        }

        IntegratedServer singleplayer = mc.getSingleplayerServer();

        if (singleplayer != null)
        {
            String levelName = singleplayer.getWorldData().getLevelName();
            return "local_" + sanitizeFileName(levelName);
        }

        return "default_world";
    }

    private static String sanitizeFileName(String raw)
    {
        String cleaned = raw.trim().replace(':', '_').replaceAll("[^a-zA-Z0-9._-]", "_");
        return cleaned.isEmpty() ? "world" : cleaned;
    }
}
