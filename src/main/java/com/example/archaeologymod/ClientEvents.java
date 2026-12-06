package com.example.archaeologymod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

@Mod.EventBusSubscriber(modid = ArchaeologyMod.MODID, value = Dist.CLIENT)
public class ClientEvents {

    // 客户端：考古时在方块表面喷出尘土粒子（模拟原版考古动画）
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getEntity().level();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        ItemStack stack = event.getItemStack();

        if (!(stack.getItem() instanceof BrushItem)) return;
        if (!state.isCollisionShapeFullBlock(level, pos)) return;
        if (state.getDestroySpeed(level, pos) < 0) return;

        // 只负责粒子动画，不干预交互
        spawnBrushParticles(level, pos, event.getFace());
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
