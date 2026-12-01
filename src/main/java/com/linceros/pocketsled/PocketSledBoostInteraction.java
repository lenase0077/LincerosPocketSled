package com.linceros.pocketsled;

import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.InteractionState;
import com.hypixel.hytale.protocol.InteractionType;
import com.hypixel.hytale.server.core.entity.InteractionContext;
import com.hypixel.hytale.server.core.modules.interaction.interaction.CooldownHandler;
import com.hypixel.hytale.server.core.modules.interaction.interaction.config.SimpleInstantInteraction;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;

/**
 * Left-click interaction for Pocket_Sled ("Type": "PocketSledBoost"):
 * triggers a festive Jingle-Bell Boost forward!
 */
public final class PocketSledBoostInteraction extends SimpleInstantInteraction {
    public static final BuilderCodec<PocketSledBoostInteraction> CODEC = BuilderCodec
            .builder(PocketSledBoostInteraction.class, PocketSledBoostInteraction::new, SimpleInstantInteraction.CODEC)
            .build();

    public PocketSledBoostInteraction() { }

    @Override
    protected void firstRun(@Nonnull InteractionType type, @Nonnull InteractionContext context,
            @Nonnull CooldownHandler cooldownHandler) {
        CommandBuffer<EntityStore> cb = context.getCommandBuffer();
        Ref<EntityStore> ref = context.getEntity();
        if (cb == null || ref == null || !ref.isValid()) {
            context.getState().state = InteractionState.Failed;
            return;
        }
        Store<EntityStore> store = cb.getStore();
        PlayerRef playerRef = store.getComponent(ref, PlayerRef.getComponentType());
        World world = store.getExternalData().getWorld();
        SledManager manager = PocketSledPlugin.getSledManager();
        if (playerRef == null || world == null || manager == null) {
            context.getState().state = InteractionState.Failed;
            return;
        }
        boolean ok = manager.triggerBoost(ref, store, cb, playerRef, world);
        context.getState().state = ok ? InteractionState.Finished : InteractionState.Failed;
    }
}
