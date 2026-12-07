package com.example.archaeologymod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = ArchaeologyMod.MODID)
public class ModEvents {

    // 考古进度（键：维度|坐标，值：当前进度，满 24 完成）
    private static final Map<String, Float> BRUSH_PROGRESS = new HashMap<>();

    // 已经考古过、掉过掉落物的方块位置
    private static final Set<String> BRUSHED_POSITIONS = new HashSet<>();

    // 正在考古的玩家：玩家 UUID -> 目标方块位置
    private static final Map<UUID, BlockPos> ACTIVE_BRUSHING = new HashMap<>();

    // 每个方块最后一次被刷的时间（用于松手后的停留与沉回）
    private static final Map<String, Long> LAST_ACTIVE = new HashMap<>();

    // 每个方块的浮起面（掉落物从哪个面浮出来）
    private static final Map<String, Direction> FACE_MAP = new HashMap<>();

    // 松手后停留 1 秒，再以每 tick 0.5 的速度沉回
    private static final int DECAY_DELAY_TICKS = 20;
    private static final float DECAY_PER_TICK = 0.5f;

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

        // 移除方块（触发容器内容物掉落），不掉方块本体
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);

        // 消耗工具耐久（和原版挖掘一致）
        player.getMainHandItem().mineBlock(level, state, pos, player);

        String key = progressKey(level, pos);
        BRUSH_PROGRESS.remove(key);
        BRUSHED_POSITIONS.remove(key);
        LAST_ACTIVE.remove(key);
        FACE_MAP.remove(key);
    }

    // ===== 需求②：右键开始考古 =====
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
        if (state.getBlock() instanceof BrushableBlock) return;

        String key = progressKey(level, pos);
        if (BRUSHED_POSITIONS.contains(key)) return;

        // 只有进度为 0（还没开始或已回退归零）时，才根据对准的面确定浮起面
        if (!BRUSH_PROGRESS.containsKey(key)) {
            FACE_MAP.put(key, event.getFace());
        }

        event.setCanceled(true);

        // 让服务端玩家也进入"使用刷子"状态，这样按住右键能持续考古
        player.startUsingItem(event.getHand());

        // 记录玩家正在考古这个方块
        ACTIVE_BRUSHING.put(player.getUUID(), pos);

        // 首次刷动音效
        level.playSound(null, pos, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 1.0f, 1.0f);
    }
    // ===== 每个游戏刻：累积进度 + 松手后停留与沉回 =====
@SubscribeEvent
public static void onServerTick(TickEvent.ServerTickEvent event) {
    if (event.phase != TickEvent.Phase.END) return;
    MinecraftServer server = event.getServer();
    if (server == null) return;

    long now = server.overworld().getGameTime();

    // 正在被考古的方块 key 集合
    Set<String> activeKeys = new HashSet<>();
    for (Map.Entry<UUID, BlockPos> e : ACTIVE_BRUSHING.entrySet()) {
        ServerPlayer sp = server.getPlayerList().getPlayer(e.getKey());
        if (sp != null) {
            activeKeys.add(progressKey(sp.level(), e.getValue()));
        }
    }

    // 1. 累积正在考古的玩家进度
    Iterator<Map.Entry<UUID, BlockPos>> it = ACTIVE_BRUSHING.entrySet().iterator();
    while (it.hasNext()) {
        Map.Entry<UUID, BlockPos> entry = it.next();
        ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
        BlockPos pos = entry.getValue();

        if (player == null) {
            it.remove();
            continue;
        }
        // 松开右键：停止累积（进度保留，稍后沉回）
        if (!player.isUsingItem()) {
            it.remove();
            continue;
        }

        ItemStack stack = player.getUseItem();
        if (!(stack.getItem() instanceof BrushItem)) {
            it.remove();
            continue;
        }

        Level level = player.level();
        BlockState state = level.getBlockState(pos);

        if (state.isAir() || !state.isCollisionShapeFullBlock(level, pos)
                || state.getBlock() instanceof BrushableBlock
                || BRUSHED_POSITIONS.contains(progressKey(level, pos))) {
            it.remove();
            continue;
        }

        String key = progressKey(level, pos);

        float progress = BRUSH_PROGRESS.getOrDefault(key, 0f)
                + 0.25f * brushSpeed(stack)
                * (1f + 0.2f * stack.getEnchantmentLevel(Enchantments.BLOCK_EFFICIENCY));
        LAST_ACTIVE.put(key, now);

        if (level.getGameTime() % 10 == 0) {
            level.playSound(null, pos, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 1.0f, 1.0f);
        }

        if (progress >= 24f) {
            BRUSH_PROGRESS.remove(key);
            LAST_ACTIVE.remove(key);
            BRUSHED_POSITIONS.add(key);

            ItemStack drop = new ItemStack(state.getBlock().asItem());
            if (!drop.isEmpty()) {
                // 从浮起面生成掉落物，并朝玩家方向飞出
                Direction face = FACE_MAP.getOrDefault(key, Direction.UP);
                FACE_MAP.remove(key);

                double sx = pos.getX() + 0.5 + face.getStepX() * 0.6;
                double sy = pos.getY() + 0.5 + face.getStepY() * 0.6;
                double sz = pos.getZ() + 0.5 + face.getStepZ() * 0.6;

                ItemEntity itemEntity = new ItemEntity(level, sx, sy, sz, drop);

                double dx = player.getX() - sx;
                double dy = player.getEyeY() - sy;
                double dz = player.getZ() - sz;
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len > 0.01) {
                    double speed = 0.35;
                    itemEntity.setDeltaMovement(dx / len * speed, dy / len * speed, dz / len * speed);
                }

                level.addFreshEntity(itemEntity);
            }

            stack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(p.getUsedItemHand()));

            it.remove();
        } else {
            BRUSH_PROGRESS.put(key, progress);
        }
    }

    // 2. 松手后：停留一段时间，再慢慢沉回
    Iterator<Map.Entry<String, Float>> decayIt = BRUSH_PROGRESS.entrySet().iterator();
    while (decayIt.hasNext()) {
        Map.Entry<String, Float> entry = decayIt.next();
        String key = entry.getKey();
        if (activeKeys.contains(key)) continue;  // 正在考古，不衰减

        long lastActive = LAST_ACTIVE.getOrDefault(key, 0L);
        if (now - lastActive < DECAY_DELAY_TICKS) continue;  // 停留阶段

        float newProgress = entry.getValue() - DECAY_PER_TICK;
        if (newProgress <= 0f) {
            decayIt.remove();
            LAST_ACTIVE.remove(key);
            FACE_MAP.remove(key);
        } else {
            entry.setValue(newProgress);
        }
    }
}
        // ===== 需求④：效率附魔可以通过铁砧 + 附魔书附到刷子上 =====
    @SubscribeEvent
    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();

        if (!(left.getItem() instanceof BrushItem)) return;
        if (!(right.getItem() instanceof EnchantedBookItem)) return;

        Map<Enchantment, Integer> bookEnchants = EnchantmentHelper.getEnchantments(right);
        Integer bookLevel = bookEnchants.get(Enchantments.BLOCK_EFFICIENCY);
        if (bookLevel == null) return;

        int currentLevel = left.getEnchantmentLevel(Enchantments.BLOCK_EFFICIENCY);
        int newLevel;
        if (bookLevel > currentLevel) {
            newLevel = bookLevel;
        } else if (bookLevel == currentLevel && currentLevel < Enchantments.BLOCK_EFFICIENCY.getMaxLevel()) {
            newLevel = currentLevel + 1;
        } else {
            return;
        }

        ItemStack output = event.getOutput().isEmpty() ? left.copy() : event.getOutput().copy();
        Map<Enchantment, Integer> enchants = new HashMap<>(EnchantmentHelper.getEnchantments(output));
        enchants.put(Enchantments.BLOCK_EFFICIENCY, newLevel);
        EnchantmentHelper.setEnchantments(enchants, output);

        event.setOutput(output);
        event.setCost(Math.max(event.getCost(), newLevel * 2));
        event.setMaterialCost(1);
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
