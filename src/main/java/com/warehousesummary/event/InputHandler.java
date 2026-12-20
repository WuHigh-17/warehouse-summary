package com.warehousesummary.event;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import fi.dy.masa.malilib.hotkeys.IHotkey;
import fi.dy.masa.malilib.hotkeys.IKeybindManager;
import fi.dy.masa.malilib.hotkeys.IKeybindProvider;
import fi.dy.masa.malilib.hotkeys.IKeyboardInputHandler;
import fi.dy.masa.malilib.hotkeys.IMouseInputHandler;
import fi.dy.masa.malilib.util.EntityUtils;
import fi.dy.masa.malilib.util.GuiUtils;

import com.warehousesummary.Reference;
import com.warehousesummary.config.Configs;
import com.warehousesummary.config.Hotkeys;
import com.warehousesummary.data.WarehouseDataManager;

public class InputHandler implements IKeybindProvider, IKeyboardInputHandler, IMouseInputHandler
{
    private static final InputHandler INSTANCE = new InputHandler();

    private InputHandler()
    {
    }

    public static InputHandler getInstance()
    {
        return INSTANCE;
    }

    @Override
    public void addKeysToMap(IKeybindManager manager)
    {
        for (IHotkey hotkey : Hotkeys.HOTKEY_LIST)
        {
            manager.addKeybindToMap(hotkey.getKeybind());
        }

        for (IHotkey hotkey : Configs.Toggles.HOTKEY_LIST)
        {
            manager.addKeybindToMap(hotkey.getKeybind());
        }
    }

    @Override
    public void addHotkeys(IKeybindManager manager)
    {
        manager.addHotkeysForCategory(Reference.MOD_NAME, Reference.MOD_ID + ".hotkeys.category.generic_hotkeys", Hotkeys.HOTKEY_LIST);
        manager.addHotkeysForCategory(Reference.MOD_NAME, Reference.MOD_ID + ".hotkeys.category.toggle_hotkeys", Configs.Toggles.HOTKEY_LIST);
    }

    @Override
    public boolean onKeyInput(KeyEvent input, boolean eventKeyState)
    {
        if (eventKeyState)
        {
            Minecraft mc = Minecraft.getInstance();

            if (GuiUtils.getCurrentScreen() == null && mc.level != null && mc.player != null)
            {
                if (mc.options.keyAttack.matches(input))
                {
                    return this.tryHandleToolSelection(mc, true);
                }
                else if (mc.options.keyUse.matches(input))
                {
                    return this.tryHandleToolSelection(mc, false);
                }
            }
        }

        return false;
    }

    @Override
    public boolean onMouseClick(MouseButtonEvent click, boolean eventButtonState)
    {
        Minecraft mc = Minecraft.getInstance();

        if (GuiUtils.getCurrentScreen() == null && mc.level != null && mc.player != null && eventButtonState)
        {
            if (mc.options.keyAttack.matchesMouse(click))
            {
                return this.tryHandleToolSelection(mc, true);
            }
            else if (mc.options.keyUse.matchesMouse(click))
            {
                return this.tryHandleToolSelection(mc, false);
            }
        }

        return false;
    }

    @Override
    public boolean onMouseScroll(double mouseX, double mouseY, double dWheel)
    {
        Minecraft mc = Minecraft.getInstance();

        if (GuiUtils.getCurrentScreen() == null &&
            mc.level != null &&
            mc.player != null &&
            dWheel != 0.0 &&
            Configs.Toggles.MOD_ENABLED.getBooleanValue() &&
            Configs.Toggles.TOOL_SELECTION_ENABLED.getBooleanValue() &&
            isHoldingSelectionTool(mc) &&
            Hotkeys.SELECTION_NUDGE_MODIFIER.getKeybind().isKeybindHeld())
        {
            int amount = dWheel > 0.0 ? 1 : -1;
            Direction lookDir = getClosestCameraLookingDirection(mc);
            return WarehouseDataManager.getInstance().nudgeSelectedCorner(lookDir, amount);
        }

        return false;
    }

    private static Direction getClosestCameraLookingDirection(Minecraft mc)
    {
        if (mc.gameRenderer != null)
        {
            Camera camera = mc.gameRenderer.mainCamera();

            if (camera != null && camera.isInitialized())
            {
                return getDirectionFromAngles(camera.xRot(), camera.yRot());
            }
        }

        Entity cameraEntity = EntityUtils.getCameraEntity();

        if (cameraEntity != null)
        {
            return getDirectionFromAngles(cameraEntity.getXRot(), cameraEntity.getYRot());
        }

        return Direction.NORTH;
    }

    private static Direction getDirectionFromAngles(float pitch, float yaw)
    {
        if (pitch > 45.0f)
        {
            return Direction.DOWN;
        }
        else if (pitch < -45.0f)
        {
            return Direction.UP;
        }

        return Direction.fromYRot(yaw);
    }

    private boolean tryHandleToolSelection(Minecraft mc, boolean isCorner1)
    {
        if (!Configs.Toggles.MOD_ENABLED.getBooleanValue() ||
            !Configs.Toggles.TOOL_SELECTION_ENABLED.getBooleanValue() ||
            mc.player == null || mc.level == null)
        {
            return false;
        }

        if (!isHoldingSelectionTool(mc))
        {
            return false;
        }

        if (mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK && mc.hitResult instanceof BlockHitResult blockHit)
        {
            BlockPos pos = blockHit.getBlockPos().immutable();

            // If right clicking a container without sneaking, allow normal opening unless sneaking
            if (!isCorner1 && !mc.player.isShiftKeyDown() && WarehouseDataManager.isTrackableContainer(mc.level, pos))
            {
                return false;
            }

            if (isCorner1)
            {
                WarehouseDataManager.getInstance().setActiveCorner1(pos);
            }
            else
            {
                WarehouseDataManager.getInstance().setActiveCorner2(pos);
            }

            return true;
        }

        return false;
    }

    public static boolean isHoldingSelectionTool(Minecraft mc)
    {
        if (mc.player == null)
        {
            return false;
        }

        ItemStack stack = mc.player.getMainHandItem();

        if (stack.isEmpty())
        {
            return false;
        }

        String configuredId = Configs.Generic.TOOL_ITEM.getStringValue().trim();

        if (configuredId.isEmpty())
        {
            return false;
        }

        Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return itemId != null && itemId.toString().equalsIgnoreCase(configuredId);
    }
}
