package com.linceros.pocketsled;

import com.hypixel.hytale.builtin.mounts.MountedComponent;
import com.hypixel.hytale.component.AddReason;
import com.hypixel.hytale.component.CommandBuffer;
import com.hypixel.hytale.component.Holder;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.math.vector.Rotation3f;
import com.hypixel.hytale.protocol.AnimationSlot;
import com.hypixel.hytale.protocol.ChangeVelocityType;
import com.hypixel.hytale.protocol.MountController;
import com.hypixel.hytale.protocol.MovementSettings;
import com.hypixel.hytale.protocol.SoundCategory;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.model.config.Model;
import com.hypixel.hytale.server.core.asset.type.model.config.ModelAsset;
import com.hypixel.hytale.server.core.asset.type.soundevent.config.SoundEvent;
import com.hypixel.hytale.server.core.entity.AnimationUtils;
import com.hypixel.hytale.server.core.entity.entities.player.movement.MovementManager;
import com.hypixel.hytale.server.core.modules.entity.component.HeadRotation;
import com.hypixel.hytale.server.core.modules.entity.component.ModelComponent;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.tracker.NetworkId;
import com.hypixel.hytale.server.core.modules.physics.component.Velocity;
import com.hypixel.hytale.server.core.modules.splitvelocity.VelocityConfig;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.ParticleUtil;
import com.hypixel.hytale.server.core.universe.world.SoundUtil;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * Manages active Pocket Sled states, 3D visual sleigh entity under the seated player,
 * silky drift movement + smooth step-up, multiplayer-safe jingle bells, slipstream trails,
 * and voluntary sled trains with zero world block mutations.
 */
public final class SledManager {
    public static final String ITEM_ID = "Pocket_Sled";
    private static final String SLEIGH_MODEL_ID = "Christmas_Sleigh";
    private static final float SLEIGH_SCALE = 2.0f;
    private static final float SLEIGH_Y_OFFSET = -0.28f;
    private static final String SIT_ANIM = "Sit";

    private static final int TRAIL_CAPACITY = 5;
    private static final long TOGGLE_DEBOUNCE_MS = 350L;
    private static final long TRAIL_RECORD_MS = 450L;
    private static final long PARTICLE_EMIT_MS = 50L;
    private static final long SNOW_SOUND_MS = 520L;
    private static final long BELL_FEEDBACK_MIN_MS = 1_800L;
    private static final long BELL_ACCENT_COOLDOWN_MS = 3_800L;
    private static final float SHARP_TURN_YAW_RAD = 0.42f;
    private static final long SPATIAL_BELL_3D_WINDOW_MS = 1_500L;
    private static final double SPATIAL_BELL_3D_RADIUS = 12.0;
    private static final long SIT_REFRESH_MS = 2_000L;
    private static final long HITCH_SPARK_MS = 300L;
    private static final double HITCH_AIM_RANGE = 5.0;
    private static final double TRAIN_FOLLOW_DIST = 2.0;
    private static final double TRAIN_MAX_PULL_SPEED = 26.0;

    private static final String FX_SNOW_TRAIL = "Block_Land_Snow_Soft";
    private static final String FX_ICE_TRAIL = "Block_Hit_Snow";
    private static final String FX_BOOST_IMPACT = "Block_Break_Snow";
    private static final String FX_SPARKS = "Block_Hit_Snow";
    private static final String FX_SLIPSTREAM_WIND = "Block_Land_Snow_Hard";

    private static final String SFX_TOGGLE = "SFX_Snow_Land";
    private static final String SFX_BOOST = "SFX_Ice_Land";
    private static final String SFX_GLIDE = "SFX_Snow_Walk";
    private static final String SFX_BELLS = "SFX_PocketSled_Bells";

    private record TrailPoint(String worldName, double x, double y, double z, long timestampMs) { }

    private record RecentBell3d(double x, double y, double z, long timestampMs) { }

    public static final class SledState {
        volatile boolean active;
        volatile long lastToggleMs;
        volatile long lastBoostMs;
        volatile long slipstreamUntilMs;
        volatile boolean caravanActive;
        volatile UUID hitchLeader;
        volatile Ref<EntityStore> sledEntityRef;
        volatile long lastParticleMs;
        volatile long lastTrailMs;
        volatile long lastSoundMs;
        volatile long lastBell2dMs;
        volatile long lastSitAnimMs;
        volatile long lastHitchSparkMs;
        volatile boolean movementDirty;
        volatile boolean lastSlipstreamApplied;
        volatile String worldName = "default";
        volatile double lastX;
        volatile double lastY;
        volatile double lastZ;
        volatile float lastYaw;
        volatile double velX;
        volatile double velY;
        volatile double velZ;
        volatile long lastVelSampleMs;
        volatile boolean wasJumping;
        final TrailPoint[] trail = new TrailPoint[TRAIL_CAPACITY];
        int trailCursor;
    }

    private final Map<UUID, SledState> states = new ConcurrentHashMap<>();
    private final Set<UUID> mutedPlayers = ConcurrentHashMap.newKeySet();
    private final Map<String, RecentBell3d> recentBell3dByWorld = new ConcurrentHashMap<>();
    private final VelocityConfig sledVelocityConfig;

    public SledManager() {
        this.sledVelocityConfig = new VelocityConfig();
        this.sledVelocityConfig.setGroundResistance(0.92f);
        this.sledVelocityConfig.setAirResistance(0.95f);
    }

    public SledState getState(UUID playerId) {
        return playerId == null ? null : states.get(playerId);
    }

    public boolean toggleMute(UUID playerId) {
        if (playerId == null) return false;
        if (mutedPlayers.remove(playerId)) {
            return false;
        }
        mutedPlayers.add(playerId);
        return true;
    }

    public boolean isMuted(UUID playerId) {
        return playerId != null && mutedPlayers.contains(playerId);
    }

    public boolean toggleSled(Ref<EntityStore> ref, Store<EntityStore> store, CommandBuffer<EntityStore> commandBuffer,
            PlayerRef playerRef, World world) {
        PocketSledConfig cfg = PocketSledPlugin.getConfig();
        if (!cfg.isEnabled()) {
            playerRef.sendMessage(Message.raw("Pocket Sled is currently disabled.").color(Color.RED));
            return false;
        }

        UUID uuid = playerRef.getUuid();
        long now = System.currentTimeMillis();
        SledState st = states.computeIfAbsent(uuid, k -> new SledState());
        if ((now - st.lastToggleMs) < TOGGLE_DEBOUNCE_MS) {
            return false;
        }
        st.lastToggleMs = now;

        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        if (transform == null) return false;
        Vector3d pos = transform.getPosition();
        float yaw = resolveYaw(ref, store, transform);
        String worldName = world.getName() != null ? world.getName() : "default";
        st.worldName = worldName;
        st.lastX = pos.x;
        st.lastY = pos.y;
        st.lastZ = pos.z;
        st.lastYaw = yaw;

        // If already sledding and aiming at another sledder, handle voluntary train hitch/unhitch!
        if (st.active && cfg.isAllowTrainHitch()) {
            if (st.hitchLeader != null) {
                st.hitchLeader = null;
                playerRef.sendMessage(Message.raw("Unhitched from the festive train!").color(Color.YELLOW));
                playSoundAt(store, pos, SFX_TOGGLE);
                return true;
            }
            UUID candidate = findHitchCandidate(uuid, worldName, pos.x, pos.y, pos.z, yaw, cfg.getMaxTrainLength());
            if (candidate != null) {
                st.hitchLeader = candidate;
                PlayerRef leaderRef = Universe.get().getPlayer(candidate);
                String leaderName = leaderRef != null && leaderRef.getUsername() != null ? leaderRef.getUsername() : "a friend";
                playerRef.sendMessage(Message.raw("Hitched onto " + leaderName + "'s Pocket Sled train! Jump or crouch to detach.").color(Color.GREEN));
                if (leaderRef != null) {
                    String myName = playerRef.getUsername() != null ? playerRef.getUsername() : "Someone";
                    leaderRef.sendMessage(Message.raw(myName + " hitched onto your Pocket Sled!").color(Color.CYAN));
                }
                emitParticle(store, FX_SPARKS, pos.x, pos.y + 0.8, pos.z, 0.45f);
                playBellsFeedback(st, playerRef, store, worldName, pos, now);
                return true;
            }
        }

        if (!st.active) {
            st.active = true;
            st.caravanActive = false;
            st.hitchLeader = null;
            st.lastBell2dMs = now;
            st.lastSitAnimMs = now;
            st.velX = 0.0;
            st.velY = 0.0;
            st.velZ = 0.0;
            st.lastVelSampleMs = now;
            recordTrailPoint(st, worldName, pos.x, pos.y, pos.z, now);
            applyMovementSettings(ref, store, playerRef, true, now < st.slipstreamUntilMs, cfg);
            st.movementDirty = true;
            st.lastSlipstreamApplied = now < st.slipstreamUntilMs;

            // Spawn 3D sleigh beneath the player + put player into Sit pose
            st.sledEntityRef = spawnSledEntity(store, commandBuffer, ref, pos, yaw);
            playSitAnimation(ref, store);

            emitParticle(store, FX_SNOW_TRAIL, pos.x, pos.y + 0.25, pos.z, 0.45f);
            emitParticle(store, FX_SPARKS, pos.x, pos.y + 0.65, pos.z, 0.45f);
            playSoundAt(store, pos, SFX_TOGGLE);
            playBells2dOnly(playerRef);
            playerRef.sendMessage(Message.raw("Pocket Sled ON! Glide with icy drift — Left-click for Jingle-Bell Boost!").color(Color.CYAN));
        } else {
            deactivateSled(uuid, st, ref, store, commandBuffer, playerRef, true);
        }
        return true;
    }

    public boolean triggerBoost(Ref<EntityStore> ref, Store<EntityStore> store, CommandBuffer<EntityStore> commandBuffer,
            PlayerRef playerRef, World world) {
        PocketSledConfig cfg = PocketSledPlugin.getConfig();
        if (!cfg.isEnabled()) {
            playerRef.sendMessage(Message.raw("Pocket Sled is currently disabled.").color(Color.RED));
            return false;
        }

        UUID uuid = playerRef.getUuid();
        SledState st = states.computeIfAbsent(uuid, k -> new SledState());
        long now = System.currentTimeMillis();

        if (!st.active) {
            if (!toggleSled(ref, store, commandBuffer, playerRef, world)) {
                return false;
            }
        }

        long rem = (st.lastBoostMs + cfg.getBoostCooldownMs()) - now;
        if (rem > 0L) {
            long sec = (rem + 999L) / 1000L;
            playerRef.sendMessage(Message.raw("Jingle-Bell Boost recharging (" + sec + "s)...").color(Color.ORANGE));
            return false;
        }

        st.hitchLeader = null;
        st.lastBoostMs = now;

        TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
        Velocity velocity = store.getComponent(ref, Velocity.getComponentType());
        if (transform == null || velocity == null) return false;

        Vector3d pos = transform.getPosition();
        float yaw = resolveYaw(ref, store, transform);
        double[] fwd = SledMath.forwardXZ(yaw);
        double strength = cfg.getBoostStrength();
        velocity.addInstruction(new Vector3d(fwd[0] * strength, 3.6, fwd[1] * strength),
                sledVelocityConfig, ChangeVelocityType.Add);

        String worldName = world.getName() != null ? world.getName() : "default";
        emitParticle(store, FX_BOOST_IMPACT, pos.x, pos.y + 0.6, pos.z, 0.65f);
        emitParticle(store, FX_SPARKS, pos.x, pos.y + 0.9, pos.z, 0.45f);
        playSoundAt(store, pos, SFX_BOOST);
        playBellsFeedback(st, playerRef, store, worldName, pos, now);
        return true;
    }

    public void tickPlayer(World world, Ref<EntityStore> ref, Store<EntityStore> store,
            CommandBuffer<EntityStore> commandBuffer, PlayerRef playerRef,
            Vector3d pos, float yaw, boolean crouching, boolean jumping, long now) {
        UUID uuid = playerRef.getUuid();
        SledState st = states.get(uuid);
        String worldName = world.getName() != null ? world.getName() : "default";
        PocketSledConfig cfg = PocketSledPlugin.getConfig();

        boolean hitTrail = isInsideOtherSledTrail(uuid, worldName, pos.x, pos.y, pos.z, cfg.getSlipstreamRadius());
        if (hitTrail) {
            SledState ensure = states.computeIfAbsent(uuid, k -> new SledState());
            boolean wasActive = now < ensure.slipstreamUntilMs;
            ensure.slipstreamUntilMs = now + cfg.getSlipstreamDurationMs();
            ensure.caravanActive = ensure.active;
            st = ensure;
            if (!wasActive && !ensure.active) {
                emitParticle(store, FX_SLIPSTREAM_WIND, pos.x, pos.y + 0.8, pos.z, 0.45f);
                playSoundAt(store, pos, SFX_GLIDE);
            }
        }

        if (st == null) return;

        double dx = pos.x - st.lastX;
        double dy = pos.y - st.lastY;
        double dz = pos.z - st.lastZ;
        boolean moved = (dx * dx + dy * dy + dz * dz) >= 0.04;
        float prevYaw = st.lastYaw;

        if (st.lastVelSampleMs > 0L) {
            double dtSec = (now - st.lastVelSampleMs) / 1000.0;
            if (dtSec >= 0.01 && dtSec <= 0.5) {
                double rvx = dx / dtSec;
                double rvy = dy / dtSec;
                double rvz = dz / dtSec;
                double hSpeed = Math.hypot(rvx, rvz);
                if (hSpeed > 30.0) {
                    double clamp = 30.0 / hSpeed;
                    rvx *= clamp;
                    rvz *= clamp;
                }
                st.velX = 0.65 * rvx + 0.35 * st.velX;
                st.velY = 0.65 * rvy + 0.35 * st.velY;
                st.velZ = 0.65 * rvz + 0.35 * st.velZ;
            } else if (dtSec > 0.5) {
                st.velX = 0.0;
                st.velY = 0.0;
                st.velZ = 0.0;
            }
        }
        st.lastVelSampleMs = now;

        st.worldName = worldName;
        st.lastX = pos.x;
        st.lastY = pos.y;
        st.lastZ = pos.z;
        st.lastYaw = yaw;

        boolean hasSlipstream = now < st.slipstreamUntilMs;
        if (!hasSlipstream) {
            st.caravanActive = false;
        }

        if (st.active) {
            // Keep the 3D sleigh entity aligned beneath the seated player
            updateSledEntityTransform(store, st, pos, yaw);

            // Re-assert Sit pose gently so jumping/stepping over curbs keeps the seated animation
            if ((now - st.lastSitAnimMs) >= SIT_REFRESH_MS) {
                st.lastSitAnimMs = now;
                playSitAnimation(ref, store);
            }

            // Record trail point for co-op slipstream
            if (moved && (now - st.lastTrailMs) >= TRAIL_RECORD_MS) {
                st.lastTrailMs = now;
                recordTrailPoint(st, worldName, pos.x, pos.y, pos.z, now);
            }

            // Voluntary train hitching physics
            if (st.hitchLeader != null) {
                SledState leaderState = states.get(st.hitchLeader);
                if (crouching || jumping || leaderState == null || !leaderState.active
                        || !worldName.equals(leaderState.worldName)) {
                    st.hitchLeader = null;
                    if (crouching || jumping) {
                        playerRef.sendMessage(Message.raw("Unhitched from the festive train!").color(Color.GRAY));
                    }
                } else {
                    double[] tow = SledMath.computeTowVelocity(
                            leaderState.lastX, leaderState.lastY, leaderState.lastZ, leaderState.lastYaw,
                            leaderState.velX, leaderState.velY, leaderState.velZ,
                            pos.x, pos.y, pos.z, TRAIN_FOLLOW_DIST, TRAIN_MAX_PULL_SPEED);
                    if (tow == null) {
                        st.hitchLeader = null;
                        playerRef.sendMessage(Message.raw("Train link stretched too far — detached!").color(Color.GRAY));
                    } else {
                        st.slipstreamUntilMs = Math.max(st.slipstreamUntilMs, now + 600L);
                        st.caravanActive = true;
                        hasSlipstream = true;
                        if (tow[0] != 0.0 || tow[1] != 0.0 || tow[2] != 0.0) {
                            Velocity vel = store.getComponent(ref, Velocity.getComponentType());
                            if (vel != null) {
                                vel.addInstruction(new Vector3d(tow[0], tow[1], tow[2]),
                                        sledVelocityConfig, ChangeVelocityType.Set);
                            }
                        }
                        if ((now - st.lastHitchSparkMs) >= HITCH_SPARK_MS) {
                            st.lastHitchSparkMs = now;
                            double mx = (pos.x + leaderState.lastX) * 0.5;
                            double my = ((pos.y + leaderState.lastY) * 0.5) + 0.85;
                            double mz = (pos.z + leaderState.lastZ) * 0.5;
                            emitParticle(store, FX_SPARKS, mx, my, mz, 0.45f);
                        }
                    }
                }
            }

            if (!st.movementDirty || st.lastSlipstreamApplied != hasSlipstream) {
                applyMovementSettings(ref, store, playerRef, true, hasSlipstream, cfg);
                st.movementDirty = true;
                st.lastSlipstreamApplied = hasSlipstream;
            }

            if (moved && (now - st.lastParticleMs) >= PARTICLE_EMIT_MS) {
                st.lastParticleMs = now;
                double[] fwd = SledMath.forwardXZ(yaw);
                double rx = -fwd[1];
                double rz = fwd[0];
                double bx = pos.x - fwd[0] * 0.25;
                double bz = pos.z - fwd[1] * 0.25;
                emitParticle(store, FX_SNOW_TRAIL, bx - rx * 0.38, pos.y + 0.08, bz - rz * 0.38, 0.36f);
                emitParticle(store, FX_SNOW_TRAIL, bx + rx * 0.38, pos.y + 0.08, bz + rz * 0.38, 0.36f);
                emitParticle(store, FX_ICE_TRAIL, pos.x - fwd[0] * 0.45, pos.y + 0.14, pos.z - fwd[1] * 0.45, 0.30f);
                if (hasSlipstream || st.caravanActive) {
                    emitParticle(store, FX_SLIPSTREAM_WIND, pos.x - fwd[0] * 0.55, pos.y + 0.22, pos.z - fwd[1] * 0.55, 0.34f);
                }
            }
            if (moved && (now - st.lastSoundMs) >= SNOW_SOUND_MS) {
                st.lastSoundMs = now;
                playSoundAt(store, pos, SFX_GLIDE);
            }
            // Reactive sleigh bell accents only on sharp drift turns or jump landings (zero ear fatigue!)
            float yawDelta = Math.abs(shortestAngleRad(yaw - prevYaw));
            boolean landed = st.wasJumping && !jumping;
            st.wasJumping = jumping;
            if (moved && (now - st.lastBell2dMs) >= BELL_ACCENT_COOLDOWN_MS
                    && (yawDelta >= SHARP_TURN_YAW_RAD || landed)) {
                st.lastBell2dMs = now;
                playBells2dOnly(playerRef);
            }
        } else {
            if (hasSlipstream) {
                if (!st.movementDirty || !st.lastSlipstreamApplied) {
                    applyMovementSettings(ref, store, playerRef, false, true, cfg);
                    st.movementDirty = true;
                    st.lastSlipstreamApplied = true;
                }
            } else if (st.movementDirty) {
                resetMovement(ref, store);
                st.movementDirty = false;
                st.lastSlipstreamApplied = false;
                states.remove(uuid);
            }
        }
    }

    public boolean unhitchPlayer(UUID playerId) {
        SledState st = playerId == null ? null : states.get(playerId);
        if (st == null || st.hitchLeader == null) return false;
        st.hitchLeader = null;
        return true;
    }

    public void onPlayerDisconnect(UUID playerId) {
        if (playerId == null) return;
        SledState removed = states.remove(playerId);
        if (removed != null && removed.sledEntityRef != null) {
            despawnSledOutsideTick(removed.worldName, removed.sledEntityRef);
            removed.sledEntityRef = null;
        }
        for (SledState other : states.values()) {
            if (playerId.equals(other.hitchLeader)) {
                other.hitchLeader = null;
            }
        }
    }

    public void cleanupAllOnShutdown() {
        for (SledState st : states.values()) {
            if (st.sledEntityRef != null) {
                despawnSledOutsideTick(st.worldName, st.sledEntityRef);
                st.sledEntityRef = null;
            }
        }
        states.clear();
        recentBell3dByWorld.clear();
    }

    private void deactivateSled(UUID uuid, SledState st, Ref<EntityStore> ref, Store<EntityStore> store,
            CommandBuffer<EntityStore> commandBuffer, PlayerRef playerRef, boolean notify) {
        st.active = false;
        st.caravanActive = false;
        st.hitchLeader = null;
        st.wasJumping = false;
        st.velX = 0.0;
        st.velY = 0.0;
        st.velZ = 0.0;
        st.lastVelSampleMs = 0L;
        for (int i = 0; i < TRAIL_CAPACITY; i++) {
            st.trail[i] = null;
        }
        for (SledState other : states.values()) {
            if (uuid.equals(other.hitchLeader)) {
                other.hitchLeader = null;
            }
        }

        if (st.sledEntityRef != null) {
            if (st.sledEntityRef.isValid()) {
                commandBuffer.removeEntity(st.sledEntityRef, RemoveReason.REMOVE);
            }
            st.sledEntityRef = null;
        }
        stopSitAnimation(ref, store);
        resetMovement(ref, store);
        st.movementDirty = false;
        st.lastSlipstreamApplied = false;
        if (notify && playerRef != null) {
            playerRef.sendMessage(Message.raw("Pocket Sled OFF.").color(Color.GRAY));
        }
    }

    public void syncSledVisual(UUID playerId, Store<EntityStore> store, Vector3d pos, float yaw) {
        SledState st = playerId == null ? null : states.get(playerId);
        if (st == null || !st.active) return;
        updateSledEntityTransform(store, st, pos, yaw);
    }

    private static Ref<EntityStore> spawnSledEntity(Store<EntityStore> store, CommandBuffer<EntityStore> commandBuffer,
            Ref<EntityStore> playerEntityRef, Vector3d pos, float yaw) {
        try {
            ModelAsset asset = ModelAsset.getAssetMap().getAsset(SLEIGH_MODEL_ID);
            if (asset == null) return null;
            Holder<EntityStore> holder = EntityStore.REGISTRY.newHolder();
            Rotation3f rot = new Rotation3f(0f, yaw, 0f);
            holder.putComponent(TransformComponent.getComponentType(),
                    new TransformComponent(new Vector3d(pos.x, pos.y + SLEIGH_Y_OFFSET, pos.z), rot));
            holder.putComponent(HeadRotation.getComponentType(), new HeadRotation(rot));
            holder.putComponent(ModelComponent.getComponentType(),
                    new ModelComponent(Model.createScaledModel(asset, SLEIGH_SCALE)));
            holder.putComponent(MountedComponent.getComponentType(),
                    new MountedComponent(playerEntityRef, new Vector3f(0f, SLEIGH_Y_OFFSET, 0f), MountController.Minecart));
            holder.putComponent(NetworkId.getComponentType(),
                    new NetworkId(store.getExternalData().takeNextNetworkId()));
            return commandBuffer.addEntity(holder, AddReason.SPAWN);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void updateSledEntityTransform(Store<EntityStore> store, SledState st, Vector3d pos, float yaw) {
        Ref<EntityStore> sRef = st.sledEntityRef;
        if (sRef == null || !sRef.isValid()) return;
        try {
            Rotation3f rot = new Rotation3f(0f, yaw, 0f);
            TransformComponent tc = store.getComponent(sRef, TransformComponent.getComponentType());
            if (tc != null) {
                tc.setPosition(new Vector3d(pos.x, pos.y + SLEIGH_Y_OFFSET, pos.z));
                tc.setRotation(rot);
            }
            HeadRotation hr = store.getComponent(sRef, HeadRotation.getComponentType());
            if (hr != null) {
                hr.setRotation(rot);
            }
        } catch (Throwable ignored) { }
    }

    private static void despawnSledOutsideTick(String worldName, Ref<EntityStore> sRef) {
        if (sRef == null) return;
        try {
            World w = worldName != null ? Universe.get().getWorld(worldName) : Universe.get().getDefaultWorld();
            if (w == null) return;
            w.execute(() -> {
                try {
                    if (sRef.isValid()) {
                        w.getEntityStore().getStore().removeEntity(sRef, RemoveReason.REMOVE);
                    }
                } catch (Throwable ignored) { }
            });
        } catch (Throwable ignored) { }
    }

    private static void playSitAnimation(Ref<EntityStore> ref, Store<EntityStore> store) {
        try {
            AnimationUtils.playAnimation(ref, AnimationSlot.Status, SIT_ANIM, true, store);
        } catch (Throwable ignored) { }
    }

    private static void stopSitAnimation(Ref<EntityStore> ref, Store<EntityStore> store) {
        try {
            AnimationUtils.stopAnimation(ref, AnimationSlot.Status, true, store);
        } catch (Throwable ignored) { }
    }

    private void playBells2dOnly(PlayerRef playerRef) {
        if (playerRef == null || isMuted(playerRef.getUuid())) return;
        try {
            SoundUtil.playSoundEvent2dToPlayer(playerRef, SFX_BELLS, SoundCategory.SFX);
        } catch (Throwable ignored) { }
    }

    private void playBellsFeedback(SledState st, PlayerRef playerRef, Store<EntityStore> store, String worldName,
            Vector3d pos, long now) {
        if (st != null && (now - st.lastBell2dMs) < BELL_FEEDBACK_MIN_MS) {
            return;
        }
        if (st != null) {
            st.lastBell2dMs = now;
        }
        RecentBell3d prev = recentBell3dByWorld.get(worldName);
        if (prev != null && SledMath.isWithinBellThrottle(
                now, prev.timestampMs(), SPATIAL_BELL_3D_WINDOW_MS,
                pos.x, pos.y, pos.z, prev.x(), prev.y(), prev.z(), SPATIAL_BELL_3D_RADIUS)) {
            playBells2dOnly(playerRef);
            return;
        }
        recentBell3dByWorld.put(worldName, new RecentBell3d(pos.x, pos.y, pos.z, now));
        playSoundAt(store, pos, SFX_BELLS);
    }

    private UUID findHitchCandidate(UUID me, String worldName, double px, double py, double pz,
            float yaw, int maxTrainLength) {
        Map<UUID, UUID> hitchMap = new HashMap<>();
        for (Map.Entry<UUID, SledState> e : states.entrySet()) {
            if (e.getValue().hitchLeader != null) {
                hitchMap.put(e.getKey(), e.getValue().hitchLeader);
            }
        }

        UUID best = null;
        double bestDistSq = HITCH_AIM_RANGE * HITCH_AIM_RANGE;
        for (Map.Entry<UUID, SledState> e : states.entrySet()) {
            UUID otherId = e.getKey();
            SledState other = e.getValue();
            if (me.equals(otherId) || !other.active || !worldName.equals(other.worldName)) continue;
            if (Math.abs(py - other.lastY) > 2.5) continue;
            double dx = other.lastX - px;
            double dz = other.lastZ - pz;
            double dSq = dx * dx + dz * dz;
            if (dSq > bestDistSq) continue;
            if (!SledMath.isFacingTarget(px, pz, yaw, other.lastX, other.lastZ)) continue;
            if (SledMath.wouldCreateCycle(me, otherId, hitchMap, maxTrainLength)) continue;
            bestDistSq = dSq;
            best = otherId;
        }
        return best;
    }

    private boolean isInsideOtherSledTrail(UUID selfId, String worldName, double px, double py, double pz, double radius) {
        for (Map.Entry<UUID, SledState> e : states.entrySet()) {
            if (selfId.equals(e.getKey())) continue;
            SledState other = e.getValue();
            if (!other.active) continue;
            for (int i = 0; i < TRAIL_CAPACITY; i++) {
                TrailPoint tp = other.trail[i];
                if (tp == null || !worldName.equals(tp.worldName())) continue;
                if (SledMath.isWithinTrailPoint(px, py, pz, tp.x(), tp.y(), tp.z(), radius)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void recordTrailPoint(SledState st, String worldName, double x, double y, double z, long now) {
        st.trail[st.trailCursor] = new TrailPoint(worldName, x, y, z, now);
        st.trailCursor = (st.trailCursor + 1) % TRAIL_CAPACITY;
    }

    private static void applyMovementSettings(Ref<EntityStore> ref, Store<EntityStore> store,
            PlayerRef playerRef, boolean sledding, boolean slipstream, PocketSledConfig cfg) {
        try {
            MovementManager mm = store.getComponent(ref, MovementManager.getComponentType());
            if (mm == null) return;
            mm.refreshDefaultSettings(ref, store);
            mm.applyDefaultSettings();
            MovementSettings s = mm.getSettings();
            if (s == null) return;

            double slipBonus = slipstream ? cfg.getSlipstreamBonusMultiplier() : 0.0;
            if (sledding) {
                float speedMul = (float) (cfg.getSledSpeedMultiplier() + slipBonus);
                float sprintMul = (float) (cfg.getSledSprintMultiplier() + slipBonus);
                s.baseSpeed *= speedMul;
                s.forwardRunSpeedMultiplier *= 1.15f;
                s.forwardSprintSpeedMultiplier *= sprintMul;
                s.acceleration *= (float) cfg.getSledDriftAcceleration();
                // Smooth step-up over single blocks & stairs without losing momentum
                s.autoJumpObstacleSpeedLoss = 0f;
                s.autoJumpObstacleSprintSpeedLoss = 0f;
                s.autoJumpDisableJumping = false;
                s.jumpForce *= 1.12f;
            } else if (slipstream) {
                float mul = (float) (1.0 + slipBonus);
                s.baseSpeed *= mul;
                s.forwardSprintSpeedMultiplier *= mul;
            }
            mm.update(playerRef.getPacketHandler());
        } catch (Throwable ignored) { }
    }

    private static void resetMovement(Ref<EntityStore> ref, Store<EntityStore> store) {
        try {
            MovementManager mm = store.getComponent(ref, MovementManager.getComponentType());
            if (mm != null) {
                mm.resetDefaultsAndUpdate(ref, store);
            }
        } catch (Throwable ignored) { }
    }

    private static void emitParticle(Store<EntityStore> store, String systemId,
            double x, double y, double z, float scale) {
        try {
            ParticleUtil.spawnParticleEffect(systemId, new Vector3d(x, y, z),
                    0f, 0f, 0f, scale, 40f, store);
        } catch (Throwable ignored) { }
    }

    private static void playSoundAt(Store<EntityStore> store, Vector3d pos, String soundId) {
        try {
            int idx = SoundEvent.getAssetMap().getIndex(soundId);
            if (idx > 0) {
                SoundUtil.playSoundEvent3d(idx, SoundCategory.SFX, pos.x, pos.y + 0.6, pos.z, store);
            }
        } catch (Throwable ignored) { }
    }

    private static float resolveYaw(Ref<EntityStore> ref, Store<EntityStore> store, TransformComponent transform) {
        HeadRotation head = store.getComponent(ref, HeadRotation.getComponentType());
        if (head != null && head.getRotation() != null) {
            return head.getRotation().y;
        }
        return transform.getRotation() != null ? transform.getRotation().y : 0f;
    }

    private static float shortestAngleRad(float delta) {
        while (delta > (float) Math.PI) delta -= (float) (2.0 * Math.PI);
        while (delta < (float) -Math.PI) delta += (float) (2.0 * Math.PI);
        return delta;
    }
}
