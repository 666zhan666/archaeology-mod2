package com.example.archaeologymod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Mod.EventBusSubscriber(modid = ArchaeologyMod.MODID)
public class ModEvents {

    // 考古进度（键：维度|坐标，值：当前进度，满 4 完成）
    private static final Map<String, Float> BRUSH_PROGRESS = new HashMap<>();

    // 已经考古过、掉过掉落物的方块位置
    private static final Set<String> BRUSHED_POSITIONS = new HashSet<>();

    // ===== 需求①：破坏完整方块不掉本体（容器内容物照掉） =====
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        Level level = player.level();
        BlockPos pos = event.getPos();
        BlockState state = event.getState();

        if (level.isClientSide()) return;
        if (!state.isCollisionShapeFullBlock(level, pos)) return;

        event.setCanceled(true);
        level.destroyBlock(pos, false);
        player.getMainHandItem().mineBlock(level, state, pos, player);

        String key = progressKey(level, pos);
        BRUSH_PROGRESS.remove(key);
        BRUSHED_POSITIONS.remove(key);
    }

    // ===== 需求②：刷子可考古任意完整方块（方块保留，每方块只掉一次） =====
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = player.level();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        ItemStack stack = event.getItemStack();

        if (!(stack.getItem() instanceof BrushItem)) return;
        if (level.isClientSide()) return;
        if (!state.isCollisionShapeFullBlock(level, pos)) return;
        if (state.getDestroySpeed(level, pos) < 0) return;

        // 可疑沙子/沙砾保持原版考古，不接管
        if (state.getBlock() instanceof BrushableBlock) return;

        String key = progressKey(level, pos);

        // 已考古过的方块：不再掉东西，也不干扰正常交互
        if (BRUSHED_POSITIONS.contains(key)) return;

        event.setCanceled(true);

        Direction face = event.getFace();
        float gain = brushSpeed(stack);
        float progress = BRUSH_PROGRESS.getOrDefault(key, 0f) + gain;

        level.playSound(null, pos, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 1.0f, 1.0f);

        if (progress >= 24f) {
            BRUSH_PROGRESS.remove(key);

            ItemStack drop = new ItemStack(state.getBlock().asItem());
            if (!drop.isEmpty()) {
                Block.popResource(level, pos, drop);
            }

            BRUSHED_POSITIONS.add(key);

            stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(p.getUsedItemHand()));
        } else {
            BRUSH_PROGRESS.put(key, progress);
        }
    }

    private static float brushSpeed(ItemStack stack) {
        if (stack.is(ArchaeologyMod.IRON_BRUSH.get())) return 1.5f;
        if (stack.is(ArchaeologyMod.DIAMOND_BRUSH.get())) return 2f;
        if (stack.is(ArchaeologyMod.NETHERITE_BRUSH.get())) return 3f;
        if (stack.is(ArchaeologyMod.GOLDEN_BRUSH.get())) return 4f;
        return 1f;
    }

    private static String progressKey(Level level, BlockPos pos) {
        return level.dimension().location() + "|" + pos.toShortString();
    }
}
