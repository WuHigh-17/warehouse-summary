package com.warehousesummary.share;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.gui.Message.MessageType;
import fi.dy.masa.malilib.util.InfoUtils;
import fi.dy.masa.malilib.util.StringUtils;

import com.warehousesummary.config.Configs;
import com.warehousesummary.data.WarehouseDataManager;
import com.warehousesummary.gui.GuiWarehouseImportConfirm;
import com.warehousesummary.selection.WarehouseRegion;
import com.warehousesummary.share.WarehouseShareCodec.SharedBlacklistEntry;
import com.warehousesummary.share.WarehouseShareCodec.SharedWarehousePayload;

/**
 * Handles warehouse share code prefill/clipboard export, incoming chat detection,
 * interactive clickable chat prompt creation, and local client-side click interception.
 */
public final class WarehouseShareManager
{
    public static final String IMPORT_COMMAND_PREFIX = "warehouse_summary_import ";
    private static final int MAX_CACHED_SHARES = 64;

    private static final LinkedHashMap<String, SharedWarehousePayload> PENDING_SHARES = new LinkedHashMap<>(32, 0.75f, true)
    {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, SharedWarehousePayload> eldest)
        {
            return this.size() > MAX_CACHED_SHARES;
        }
    };

    private static int nextTokenSeq = 1;

    private WarehouseShareManager()
    {
    }

    public static void clearSessionCache()
    {
        PENDING_SHARES.clear();
    }

    public static String getCurrentDimensionLocation(Minecraft mc)
    {
        if (mc.level != null && mc.level.dimension() != null && mc.level.dimension().identifier() != null)
        {
            return mc.level.dimension().identifier().toString();
        }

        return "minecraft:overworld";
    }

    public static void shareWarehouse(Minecraft mc, WarehouseRegion region, boolean forceClipboard)
    {
        shareWarehouse(mc, region, getCurrentDimensionLocation(mc), forceClipboard);
    }

    /**
     * Shares the specified warehouse with its explicit dimension location:
     * - If forceClipboard is true or encoded length exceeds chat's 256-char limit, copies to clipboard.
     * - Otherwise opens ChatScreen with the share text prefilled (never auto-sends).
     */
    public static void shareWarehouse(Minecraft mc, WarehouseRegion region, String dimensionLocation, boolean forceClipboard)
    {
        if (region == null || !region.isComplete())
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.WARNING, "warehouse_summary.message.share_region_incomplete");
            return;
        }

        String dim = (dimensionLocation != null && !dimensionLocation.isBlank())
                ? dimensionLocation
                : getCurrentDimensionLocation(mc);
        String code = WarehouseShareCodec.encode(region, dim);

        if (code.isEmpty())
        {
            return;
        }

        if (forceClipboard)
        {
            mc.keyboardHandler.setClipboard(code);
            InfoUtils.showGuiOrInGameMessage(MessageType.SUCCESS, "warehouse_summary.message.share_copied_clipboard",
                    region.getName(), code.length());
            return;
        }

        if (code.length() > WarehouseShareCodec.MAX_CHAT_LENGTH)
        {
            mc.keyboardHandler.setClipboard(code);
            InfoUtils.showGuiOrInGameMessage(MessageType.WARNING, "warehouse_summary.message.share_too_long_copied",
                    code.length(), WarehouseShareCodec.MAX_CHAT_LENGTH);
            return;
        }

        GuiBase.openGui(new ChatScreen(code, false));
        InfoUtils.printActionbarMessage("warehouse_summary.message.share_prefilled_chat", region.getName());
    }

    /**
     * Inspects an incoming chat message and returns a client-side interactive import prompt
     * if a valid warehouse share payload is found.
     */
    @Nullable
    public static Component tryCreateImportPrompt(@Nullable Component incomingMessage)
    {
        if (!Configs.Toggles.MOD_ENABLED.getBooleanValue() || incomingMessage == null)
        {
            return null;
        }

        String plain = incomingMessage.getString();

        if (!plain.contains(WarehouseShareCodec.PREFIX))
        {
            return null;
        }

        SharedWarehousePayload payload = WarehouseShareCodec.extractAndDecode(plain);

        if (payload == null)
        {
            return null;
        }

        String token = Integer.toHexString(nextTokenSeq++);
        PENDING_SHARES.put(token, payload);

        Minecraft mc = Minecraft.getInstance();
        String currentDim = getCurrentDimensionLocation(mc);
        boolean sameDim = currentDim.equals(payload.dimensionLocation());

        String sizeText = payload.getSizeX() + "x" + payload.getSizeY() + "x" + payload.getSizeZ();
        MutableComponent hover = buildHoverTooltip(payload, currentDim, sameDim);

        MutableComponent prefix = Component.literal("[" + StringUtils.translate("warehouse_summary.chat.prefix") + "] ")
                .withStyle(ChatFormatting.AQUA);

        MutableComponent body = Component.literal(StringUtils.translate("warehouse_summary.chat.share_received",
                payload.name(), sizeText, payload.blacklists().size()))
                .withStyle(Style.EMPTY
                        .withColor(ChatFormatting.GRAY)
                        .withHoverEvent(new HoverEvent.ShowText(hover)));

        MutableComponent importButton = Component.literal(" [" + StringUtils.translate("warehouse_summary.chat.button_import") + "]")
                .withStyle(Style.EMPTY
                        .withColor(ChatFormatting.GREEN)
                        .withBold(true)
                        .withClickEvent(new ClickEvent.RunCommand("/" + IMPORT_COMMAND_PREFIX + token))
                        .withHoverEvent(new HoverEvent.ShowText(hover)));

        return prefix.append(body).append(importButton);
    }

    private static MutableComponent buildHoverTooltip(SharedWarehousePayload payload, String currentDim, boolean sameDim)
    {
        MutableComponent tip = Component.literal(StringUtils.translate("warehouse_summary.share.tooltip.name", payload.name()))
                .withStyle(ChatFormatting.WHITE);

        String targetDimName = WarehouseDataManager.getDimensionDisplayName(
                WarehouseDataManager.toDimensionStorageId(payload.dimensionLocation()));
        String currentDimName = WarehouseDataManager.getDimensionDisplayName(
                WarehouseDataManager.toDimensionStorageId(currentDim));

        tip.append("\n").append(Component.literal(StringUtils.translate("warehouse_summary.share.tooltip.dimension",
                        targetDimName))
                .withStyle(sameDim ? ChatFormatting.GRAY : ChatFormatting.GOLD));

        if (!sameDim)
        {
            tip.append("\n").append(Component.literal(StringUtils.translate("warehouse_summary.share.tooltip.dimension_mismatch",
                            targetDimName, currentDimName))
                    .withStyle(ChatFormatting.GOLD));
        }

        tip.append("\n").append(Component.literal(StringUtils.translate("warehouse_summary.share.tooltip.corners",
                        formatPos(payload.corner1()), formatPos(payload.corner2())))
                .withStyle(ChatFormatting.AQUA));

        tip.append("\n").append(Component.literal(StringUtils.translate("warehouse_summary.share.tooltip.size",
                        payload.getSizeX(), payload.getSizeY(), payload.getSizeZ()))
                .withStyle(ChatFormatting.GRAY));

        if (!payload.blacklists().isEmpty())
        {
            tip.append("\n").append(Component.literal(StringUtils.translate("warehouse_summary.share.tooltip.blacklists",
                            payload.blacklists().size()))
                    .withStyle(ChatFormatting.RED));

            int shown = Math.min(4, payload.blacklists().size());

            for (int i = 0; i < shown; ++i)
            {
                SharedBlacklistEntry bl = payload.blacklists().get(i);
                tip.append("\n").append(Component.literal("  - " + bl.name() + " (" +
                                bl.getSizeX() + "x" + bl.getSizeY() + "x" + bl.getSizeZ() + ")")
                        .withStyle(ChatFormatting.GRAY));
            }

            if (payload.blacklists().size() > shown)
            {
                tip.append("\n").append(Component.literal("  ... +" + (payload.blacklists().size() - shown))
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        }

        tip.append("\n").append(Component.literal(StringUtils.translate("warehouse_summary.share.tooltip.click_to_import"))
                .withStyle(ChatFormatting.GREEN));

        return tip;
    }

    private static String formatPos(net.minecraft.core.BlockPos pos)
    {
        return "(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
    }

    /**
     * Intercepts client-side click commands from our chat import buttons before they are ever sent to the server.
     * Returns true if the command belonged to Warehouse Summary and was handled locally.
     */
    public static boolean handleClickCommand(@Nullable String rawCommand, Minecraft mc, @Nullable Screen currentScreen)
    {
        if (rawCommand == null)
        {
            return false;
        }

        String trimmed = rawCommand.startsWith("/") ? rawCommand.substring(1) : rawCommand;

        if (!trimmed.startsWith(IMPORT_COMMAND_PREFIX))
        {
            return false;
        }

        String token = trimmed.substring(IMPORT_COMMAND_PREFIX.length()).trim();
        SharedWarehousePayload payload = PENDING_SHARES.get(token);

        if (payload == null)
        {
            InfoUtils.showGuiOrInGameMessage(MessageType.WARNING, "warehouse_summary.message.share_expired");
            return true;
        }

        Screen parent = (currentScreen instanceof ChatScreen) ? null : currentScreen;
        GuiBase.openGui(new GuiWarehouseImportConfirm(payload, parent));
        return true;
    }
}
