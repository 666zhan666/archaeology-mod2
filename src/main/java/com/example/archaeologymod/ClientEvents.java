package com.example.archaeologymod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

@Mod.EventBusSubscriber(modid = ArchaeologyMod.MODID, value = Dist.CLIENT)
public class ClientEvents {

    private static final Map<BlockPos, Float> CLIENT_PROGRESS = new HashMap<>();
    private static final Set<BlockPos> CLIENT_DONE = new HashSet<>();
    private static final Map<BlockPos, Long> CLIENT_LAST_ACTIVE = new HashMap<>();

    // 每个方块的浮起面
    private static final Map<BlockPos, Direction> CLIENT_FACE_MAP = new HashMap<>();

    // 客户端当前正在考古的方块
    private static BlockPos CLIENT_ACTIVE_POS = null;

    private static final int DECAY_DELAY_TICKS = 20;
    private static final float DECAY_PER_TICK = 0.5f;

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getEntity().level();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        ItemStack stack = event.getItemStack();

        if (!(stack.getItem() instanceof BrushItem)) return;
        if (!state.isCollisionShapeFullBlock(level, pos)) return;
        if (state.getDestroySpeed(level, pos) < 0) return;
        if (state.getBlock() instanceof BrushableBlock) return;

        event.setUseItem(Event.Result.ALLOW);

        if (!CLIENT_DONE.contains(pos)) {
            CLIENT_ACTIVE_POS = pos;
            // 只有进度为 0 时才确定浮起面
            if (!CLIENT_PROGRESS.containsKey(pos)) {
                CLIENT_FACE_MAP.put(pos, event.getFace());
            }
        }

        spawnBrushParticles(level, pos, event.getFace());
    }
    // 客户端每 tick：累积进度 + 松手后停留与沉回
@SubscribeEvent
public static void onClientTick(TickEvent.ClientTickEvent event) {
    if (event.phase != TickEvent.Phase.END) return;
    Minecraft mc = Minecraft.getInstance();
    LocalPlayer player = mc.player;
    Level level = mc.level;
    if (player == null || level == null) return;

    long now = level.getGameTime();

    boolean isBrushing = player.isUsingItem()
            && player.getUseItem().getItem() instanceof BrushItem
            && CLIENT_ACTIVE_POS != null;

    if (isBrushing) {
        BlockPos pos = CLIENT_ACTIVE_POS;
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            CLIENT_PROGRESS.remove(pos);
            CLIENT_ACTIVE_POS = null;
        } else {
            ItemStack stack = player.getUseItem();
            float progress = CLIENT_PROGRESS.getOrDefault(pos, 0f)
        + 0.25f * brushSpeed(stack)
        * (1f + 0.2f * stack.getEnchantmentLevel(Enchantments.BLOCK_EFFICIENCY));
            CLIENT_LAST_ACTIVE.put(pos, now);
            if (progress >= 24f) {
                CLIENT_PROGRESS.remove(pos);
                CLIENT_LAST_ACTIVE.remove(pos);
                CLIENT_FACE_MAP.remove(pos);
                CLIENT_DONE.add(pos);
                CLIENT_ACTIVE_POS = null;
            } else {
                CLIENT_PROGRESS.put(pos, progress);
            }
        }
    } else {
        CLIENT_ACTIVE_POS = null;
    }

    // 松手后：停留一段时间，再慢慢沉回
    Iterator<Map.Entry<BlockPos, Float>> it = CLIENT_PROGRESS.entrySet().iterator();
    while (it.hasNext()) {
        Map.Entry<BlockPos, Float> entry = it.next();
        BlockPos pos = entry.getKey();
        if (pos.equals(CLIENT_ACTIVE_POS)) continue;

        long lastActive = CLIENT_LAST_ACTIVE.getOrDefault(pos, 0L);
        if (now - lastActive < DECAY_DELAY_TICKS) continue;

        float newProgress = entry.getValue() - DECAY_PER_TICK;
        if (newProgress <= 0f) {
            it.remove();
            CLIENT_LAST_ACTIVE.remove(pos);
            CLIENT_FACE_MAP.remove(pos);
        } else {
            entry.setValue(newProgress);
        }
    }
}
        // 渲染"掉落物从方块表面慢慢浮起"
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;

        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null || CLIENT_PROGRESS.isEmpty()) return;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        Camera camera = event.getCamera();

        Iterator<Map.Entry<BlockPos, Float>> it = CLIENT_PROGRESS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Float> entry = it.next();
            BlockPos pos = entry.getKey();
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                it.remove();
                continue;
            }

            ItemStack item = new ItemStack(state.getBlock().asItem());
            if (item.isEmpty()) continue;

            float reveal = entry.getValue() / 24f;

            // 根据浮起面计算物品位置
            Direction face = CLIENT_FACE_MAP.get(pos);
            if (face == null) face = Direction.UP;

            double x = pos.getX() + 0.5 + face.getStepX() * reveal * 0.65;
            double y = pos.getY() + 0.5 + face.getStepY() * reveal * 0.65;
            double z = pos.getZ() + 0.5 + face.getStepZ() * reveal * 0.65;

            // 用浮起面外侧的光照（方块内部光照为 0，会导致纯黑）
            int light = LevelRenderer.getLightColor(level, pos.relative(face));

            pose.pushPose();
            pose.translate(x - camera.getPosition().x,
                           y - camera.getPosition().y,
                           z - camera.getPosition().z);

            pose.scale(0.5f, 0.5f, 0.5f);

            mc.getItemRenderer().renderStatic(item, ItemDisplayContext.FIXED,
                    light, OverlayTexture.NO_OVERLAY, pose, buffer, level, 0);
            pose.popPose();
        }

        buffer.endBatch();
    }

    private static float brushSpeed(ItemStack stack) {
        if (stack.is(ArchaeologyMod.IRON_BRUSH.get())) return 1.5f;
        if (stack.is(ArchaeologyMod.DIAMOND_BRUSH.get())) return 2f;
        if (stack.is(ArchaeologyMod.NETHERITE_BRUSH.get())) return 3f;
        if (stack.is(ArchaeologyMod.GOLDEN_BRUSH.get())) return 4f;
        return 1f;
    }

    private static void spawnBrushParticles(Level level, BlockPos pos, Direction face) {
        RandomSource random = level.random;
        DustParticleOptions dust = new DustParticleOptions(
                new Vector3f(0.76f, 0.66f, 0.48f), 1.0f);

        for (int i = 0; i < 12; i++) {
            double ox = face.getStepX();
            double oy = face.getStepY();
            double oz = face.getStepZ();

            double x = pos.getX() + 0.5 + ox * 0.6 + (random.nextDouble() - 0.5) * 0.9;
            double y = pos.getY() + 0.5 + oy * 0.6 + (random.nextDouble() - 0.5) * 0.9;
            double z = pos.getZ() + 0.5 + oz * 0.6 + (random.nextDouble() - 0.5) * 0.9;

            double vx = ox * 0.2 + (random.nextDouble() - 0.5) * 0.1;
            double vy = oy * 0.2 + random.nextDouble() * 0.1;
            double vz = oz * 0.2 + (random.nextDouble() - 0.5) * 0.1;

            level.addParticle(dust, x, y, z, vx, vy, vz);
        }
    }
}
