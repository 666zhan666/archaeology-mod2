package com.example.archaeologymod;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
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

    // 客户端本地的考古进度（用于渲染"物品浮起"动画）
    private static final Map<BlockPos, Float> CLIENT_PROGRESS = new HashMap<>();
    private static final Set<BlockPos> CLIENT_DONE = new HashSet<>();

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

        // 让按住右键像原版考古一样连续触发（也顺带激活了刷子挥动动画）
        event.setUseItem(Event.Result.ALLOW);

        // 本地维护进度，驱动浮起动画
        if (!CLIENT_DONE.contains(pos)) {
            float progress = CLIENT_PROGRESS.getOrDefault(pos, 0f) + brushSpeed(stack);
            if (progress >= 24f) {
                CLIENT_PROGRESS.remove(pos);
                CLIENT_DONE.add(pos);
            } else {
                CLIENT_PROGRESS.put(pos, progress);
            }
        }

        spawnBrushParticles(level, pos, event.getFace());
    }

    // 渲染"掉落物从方块表面慢慢浮起"的动画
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

            // 0 → 1：物品从方块内部慢慢浮出表面
            float reveal = entry.getValue() / 24f;

            double x = pos.getX() + 0.5;
            double y = pos.getY() + 0.5 + reveal * 0.65; // 从方块中心升到顶部上方
            double z = pos.getZ() + 0.5;

            int light = LevelRenderer.getLightColor(level, pos);

            pose.pushPose();
            pose.translate(x - camera.getPosition().x,
                           y - camera.getPosition().y,
                           z - camera.getPosition().z);

            // 固定大小、固定朝向，像原版一样从方块里露出来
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
     
