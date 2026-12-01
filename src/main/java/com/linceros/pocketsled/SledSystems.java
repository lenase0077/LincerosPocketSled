package com.linceros.pocketsled;

import com.hypixel.hytale.component.Archetype;
import com.hypixel.hytale.component.ArchetypeChunk;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.component.query.Query;
import com.hypixel.hytale.component.system.EntityEventSystem;
import com.hypixel.hytale.component.system.tick.EntityTickingSystem;
import com.hypixel.hytale.protocol.MovementStates;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.movement.MovementStatesComponent;
import com.hypixel.hytale.server.core.event.events.ecs.PlaceBlockEvent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import org.joml.Vector3d;

/**
 * ECS systems for Pocket Sled:
 *  - SledTickSystem: throttled 100ms tick updating snow trails, slipstream buffs, and voluntary train towing
 *  - PreventSledPlaceSystem: prevents Pocket_Sled from being placed on the ground as a solid block
 */
public final class SledSystems {
    private SledSystems() { }

    public static final class SledTickSystem extends EntityTickingSystem<EntityStore> {
        private static final long ACTIVE_TICK_MS = 50L;
        private static final long IDLE_TICK_MS = 150L;
        private final SledManager manager;
        private final ComponentType<EntityStore, Player> playerType;
        private final ComponentType<EntityStore, TransformComponent> transformType;
        private final ComponentType<EntityStore, PlayerRef> playerRefType;
        private final Query<EntityStore> query;
        private final Map<UUID, Long> lastTickByPlayer = new ConcurrentHashMap<>();

        public SledTickSystem(SledManager manager) {
            this.manager = manager;
            this.playerType = EntityModule.get().getPlayerComponentType();
            this.transformType = TransformComponent.getComponentType();
            this.playerRefType = PlayerRef.getComponentType();
            this.query = Query.and(this.playerType, this.transformType, this.playerRefType);
        }

        @Override
        @Nonnull
        public Query<EntityStore> getQuery() {
            return this.query;
        }

        @Override
        public boolean isParallel(int archetypeChunkSize, int taskCount) {
            return false;
        }

        @Override
        public void tick(float dt, int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer) {
            PlayerRef playerRef = chunk.getComponent(index, playerRefType);
            TransformComponent transform = chunk.getComponent(index, transformType);
            World world = store.getExternalData().getWorld();
            if (playerRef == null || transform == null || world == null) return;

            UUID pid = playerRef.getUuid();
            Ref<EntityStore> ref = chunk.getReferenceTo(index);
            Vector3d pos = transform.getPosition();

            float yaw = transform.getRotation() != null ? transform.getRotation().y : 0f;
            HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
            if (head != null && head.getRotation() != null) {
                yaw = head.getRotation().y;
            }

            long now = System.currentTimeMillis();
            SledManager.SledState st = manager.getState(pid);
            if (st != null && st.active) {
                manager.syncSledVisual(pid, store, pos, yaw);
            }
            long interval = (st != null && st.active) ? ACTIVE_TICK_MS : IDLE_TICK_MS;
            Long prev = lastTickByPlayer.get(pid);
            if (prev != null && (now - prev) < interval) return;
            lastTickByPlayer.put(pid, now);

            boolean crouching = false;
            boolean jumping = false;
            MovementStatesComponent msc = store.getComponent(ref, MovementStatesComponent.getComponentType());
            if (msc != null && msc.getMovementStates() != null) {
                MovementStates ms = msc.getMovementStates();
                crouching = ms.crouching;
                jumping = ms.jumping;
            }

            manager.tickPlayer(world, ref, store, commandBuffer, playerRef, pos, yaw, crouching, jumping, now);
        }
    }

    public static final class PreventSledPlaceSystem extends EntityEventSystem<EntityStore, PlaceBlockEvent> {
        public PreventSledPlaceSystem() {
            super(PlaceBlockEvent.class);
        }

        @Nullable
        @Override
        public Query<EntityStore> getQuery() {
            return Archetype.empty();
        }

        @Override
        public void handle(int index, @Nonnull ArchetypeChunk<EntityStore> chunk,
                @Nonnull Store<EntityStore> store, @Nonnull CommandBuffer<EntityStore> commandBuffer,
                @Nonnull PlaceBlockEvent event) {
            if (event.isCancelled()) return;
            ItemStack item = event.getItemInHand();
            if (item == null || item.isEmpty()) return;
            String key = item.getBlockKey();
            if (key == null || key.isEmpty()) key = item.getItemId();
            if (key != null && key.contains(SledManager.ITEM_ID)) {
                event.setCancelled(true);
            }
        }
    }
}
