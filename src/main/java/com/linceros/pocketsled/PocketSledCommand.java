package com.linceros.pocketsled;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.CombinedItemContainer;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.awt.Color;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nonnull;

public final class PocketSledCommand extends CommandBase {
    public static final String ADMIN_PERMISSION = "linceros.pocketsled.admin";

    public PocketSledCommand(SledManager manager) {
        super("pocketsled", "Pocket Sled status, train controls, and settings");
        requireNoPermission();
        addSubCommand(new StatusSubCommand(manager));
        addSubCommand(new UnhitchSubCommand(manager));
        addSubCommand(new MuteSubCommand(manager));
        addSubCommand(new GiveSubCommand());
        addSubCommand(new SetOptionSubCommand());
        addSubCommand(new ReloadSubCommand());
    }

    @Override
    protected void executeSync(@Nonnull CommandContext context) {
        context.sendMessage(Message.raw("=== LincerosPocketSled Commands ===").color(Color.YELLOW));
        context.sendMessage(Message.raw("/pocketsled status - Show active sled, caravan & train status").color(Color.WHITE));
        context.sendMessage(Message.raw("/pocketsled unhitch - Detach from a sled train").color(Color.WHITE));
        context.sendMessage(Message.raw("/pocketsled mute - Mute/unmute personal sleigh bell chimes").color(Color.WHITE));
        context.sendMessage(Message.raw("--- Admin (" + ADMIN_PERMISSION + ") ---").color(Color.GRAY));
        context.sendMessage(Message.raw("/pocketsled give - Give yourself a Festive Pocket Sled").color(Color.WHITE));
        context.sendMessage(Message.raw("/pocketsled set <option> <value> - Configure speed, drift, slipstream, boost, train").color(Color.WHITE));
        context.sendMessage(Message.raw("/pocketsled reload - Reload configuration from disk").color(Color.WHITE));
    }

    private static final class StatusSubCommand extends CommandBase {
        private final SledManager manager;

        StatusSubCommand(SledManager manager) {
            super("status", "Show Pocket Sled status and config");
            this.manager = manager;
            requireNoPermission();
        }

        @Override
        protected void executeSync(@Nonnull CommandContext context) {
            PocketSledConfig cfg = PocketSledPlugin.getConfig();
            context.sendMessage(Message.raw("=== Pocket Sled Status ===").color(Color.YELLOW));
            context.sendMessage(Message.raw(String.format(Locale.ROOT,
                    "Enabled: %s  |  Speed: %.2fx  |  DriftAccel: %.2f  |  Slipstream: +%.0f%% (r=%.1f)",
                    onOff(cfg.isEnabled()), cfg.getSledSpeedMultiplier(), cfg.getSledDriftAcceleration(),
                    cfg.getSlipstreamBonusMultiplier() * 100.0, cfg.getSlipstreamRadius())).color(Color.CYAN));
            context.sendMessage(Message.raw(String.format(Locale.ROOT,
                    "Boost: %.1f (cd %ds)  |  TrainHitch: %s (max %d)",
                    cfg.getBoostStrength(), cfg.getBoostCooldownMs() / 1000,
                    onOff(cfg.isAllowTrainHitch()), cfg.getMaxTrainLength())).color(Color.CYAN));

            if (context.isPlayer()) {
                UUID pid = context.sender().getUuid();
                SledManager.SledState st = manager.getState(pid);
                boolean active = st != null && st.active;
                boolean slip = st != null && System.currentTimeMillis() < st.slipstreamUntilMs;
                boolean hitched = st != null && st.hitchLeader != null;
                context.sendMessage(Message.raw("Your Sled: " + (active ? "ACTIVE" : "IDLE")
                        + (slip ? " [CARAVAN BOOST]" : "")
                        + (hitched ? " [HITCHED]" : ""))
                        .color(active ? Color.GREEN : Color.GRAY));
            }
        }
    }

    private static final class UnhitchSubCommand extends CommandBase {
        private final SledManager manager;

        UnhitchSubCommand(SledManager manager) {
            super("unhitch", "Detach from your current Pocket Sled train");
            this.manager = manager;
            requireNoPermission();
        }

        @Override
        protected void executeSync(@Nonnull CommandContext context) {
            if (!context.isPlayer()) return;
            boolean detached = manager.unhitchPlayer(context.sender().getUuid());
            context.sendMessage(Message.raw(detached
                    ? "Detached from the festive sled train."
                    : "You are not currently hitched to a sled.").color(detached ? Color.GREEN : Color.YELLOW));
        }
    }

    private static final class MuteSubCommand extends CommandBase {
        private final SledManager manager;

        MuteSubCommand(SledManager manager) {
            super("mute", "Toggle your personal Pocket Sled jingle bells on/off");
            this.manager = manager;
            requireNoPermission();
        }

        @Override
        protected void executeSync(@Nonnull CommandContext context) {
            if (!context.isPlayer()) return;
            boolean muted = manager.toggleMute(context.sender().getUuid());
            context.sendMessage(Message.raw(muted
                    ? "Pocket Sled sleigh bells MUTED."
                    : "Pocket Sled sleigh bells UNMUTED.")
                    .color(muted ? Color.ORANGE : Color.GREEN));
        }
    }

    private static final class GiveSubCommand extends AbstractPlayerCommand {
        GiveSubCommand() {
            super("give", "Give yourself a Festive Pocket Sled (admin)");
            requirePermission(ADMIN_PERMISSION);
        }

        @Override
        protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
                @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef playerRef, @Nonnull World world) {
            CombinedItemContainer inv = InventoryComponent.getCombined(store, ref, InventoryComponent.HOTBAR_STORAGE_BACKPACK);
            inv.addItemStack(new ItemStack(SledManager.ITEM_ID, 1));
            context.sendMessage(Message.raw("Gave 1x Festive Pocket Sled!").color(Color.GREEN));
        }
    }

    private static final class SetOptionSubCommand extends CommandBase {
        SetOptionSubCommand() {
            super("set", "Configure Pocket Sled options");
            requirePermission(ADMIN_PERMISSION);
            setAllowsExtraArguments(true);
        }

        @Override
        protected void executeSync(@Nonnull CommandContext context) {
            String[] tokens = tokenize(context);
            if (tokens.length < 4) {
                context.sendMessage(Message.raw("Usage: /pocketsled set <option> <value>").color(Color.YELLOW));
                context.sendMessage(Message.raw("Options: enabled, speed, sprint, drift, slipstream, radius, boostcd, boost, train, maxtrain")
                        .color(Color.GRAY));
                return;
            }
            String opt = tokens[2].toLowerCase(Locale.ROOT);
            String val = tokens[3].toLowerCase(Locale.ROOT);
            PocketSledConfig cfg = PocketSledPlugin.getConfig();
            try {
                switch (opt) {
                    case "enabled" -> cfg.setEnabled(parseBool(val));
                    case "speed" -> cfg.setSledSpeedMultiplier(Double.parseDouble(val));
                    case "sprint" -> cfg.setSledSprintMultiplier(Double.parseDouble(val));
                    case "drift" -> cfg.setSledDriftAcceleration(Double.parseDouble(val));
                    case "slipstream" -> cfg.setSlipstreamBonusMultiplier(Double.parseDouble(val));
                    case "radius" -> cfg.setSlipstreamRadius(Double.parseDouble(val));
                    case "boostcd" -> cfg.setBoostCooldownMs(Integer.parseInt(val));
                    case "boost" -> cfg.setBoostStrength(Double.parseDouble(val));
                    case "train" -> cfg.setAllowTrainHitch(parseBool(val));
                    case "maxtrain" -> cfg.setMaxTrainLength(Integer.parseInt(val));
                    default -> {
                        context.sendMessage(Message.raw("Unknown option: " + opt).color(Color.RED));
                        return;
                    }
                }
                PocketSledPlugin.getInstance().saveConfig();
                context.sendMessage(Message.raw("Updated " + opt + " = " + val).color(Color.GREEN));
            } catch (IllegalArgumentException e) {
                context.sendMessage(Message.raw("Invalid value for " + opt + ": " + val).color(Color.RED));
            }
        }
    }

    private static final class ReloadSubCommand extends CommandBase {
        ReloadSubCommand() {
            super("reload", "Reload Pocket Sled configuration");
            requirePermission(ADMIN_PERMISSION);
        }

        @Override
        protected void executeSync(@Nonnull CommandContext context) {
            PocketSledPlugin.getInstance().reloadConfig();
            context.sendMessage(Message.raw("Pocket Sled configuration reloaded.").color(Color.GREEN));
        }
    }

    private static String[] tokenize(CommandContext context) {
        String input = context.getInputString();
        return input != null ? input.trim().split("\\s+") : new String[0];
    }

    private static boolean parseBool(String v) {
        if ("true".equals(v) || "on".equals(v) || "yes".equals(v) || "1".equals(v)) return true;
        if ("false".equals(v) || "off".equals(v) || "no".equals(v) || "0".equals(v)) return false;
        throw new IllegalArgumentException("Expected true/false");
    }

    private static String onOff(boolean b) {
        return b ? "ON" : "OFF";
    }
}
