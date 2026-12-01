package com.linceros.pocketsled;

import com.hypixel.hytale.server.core.event.events.player.PlayerDisconnectEvent;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import com.hypixel.hytale.server.core.util.Config;
import java.util.logging.Level;
import javax.annotation.Nonnull;

public final class PocketSledPlugin extends JavaPlugin {
    private static PocketSledPlugin instance;
    private static SledManager sledManager;

    private final Config<PocketSledConfig> config;

    public PocketSledPlugin(@Nonnull JavaPluginInit init) {
        super(init);
        instance = this;
        this.config = withConfig("pocketsled", PocketSledConfig.CODEC);
    }

    public static PocketSledPlugin getInstance() {
        return instance;
    }

    public static PocketSledConfig getConfig() {
        return instance.config.get();
    }

    public static SledManager getSledManager() {
        return sledManager;
    }

    public void saveConfig() {
        this.config.save();
    }

    public void reloadConfig() {
        this.config.load().join();
        if (!getConfig().validateAndFix()) {
            this.config.save();
        }
    }

    @Override
    protected void setup() {
        this.config.load().join();
        if (!getConfig().validateAndFix()) {
            getLogger().at(Level.WARNING).log("Adjusted out-of-range PocketSled config values to safe bounds.");
        }
        this.config.save();

        sledManager = new SledManager();

        getCodecRegistry(Interaction.CODEC).register(
                "PocketSledToggle", PocketSledToggleInteraction.class, PocketSledToggleInteraction.CODEC);
        getCodecRegistry(Interaction.CODEC).register(
                "PocketSledBoost", PocketSledBoostInteraction.class, PocketSledBoostInteraction.CODEC);

        getEntityStoreRegistry().registerSystem(new SledSystems.SledTickSystem(sledManager));
        getEntityStoreRegistry().registerSystem(new SledSystems.PreventSledPlaceSystem());

        getEventRegistry().registerGlobal(PlayerDisconnectEvent.class, event -> {
            if (event.getPlayerRef() != null) {
                sledManager.onPlayerDisconnect(event.getPlayerRef().getUuid());
            }
        });

        getCommandRegistry().registerCommand(new PocketSledCommand(sledManager));

        getLogger().at(Level.INFO).log("LincerosPocketSled v1.0.0 ready (speed=%.2fx, slipstream=+%.0f%%, trainHitch=%s)",
                getConfig().getSledSpeedMultiplier(),
                getConfig().getSlipstreamBonusMultiplier() * 100.0,
                getConfig().isAllowTrainHitch());
    }

    @Override
    protected void shutdown() {
        if (sledManager != null) {
            sledManager.cleanupAllOnShutdown();
        }
    }
}
