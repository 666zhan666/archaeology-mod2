package com.example.archaeologymod;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

import java.util.ArrayList;
import java.util.List;

public class RandomItemLootModifier extends LootModifier {

    public static final Codec<RandomItemLootModifier> CODEC = RecordCodecBuilder.create(
            instance -> codecStart(instance).apply(instance, RandomItemLootModifier::new)
    );

    protected RandomItemLootModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        // 考古掉落的战利品上下文里没有方块状态，改用掉落位置判断
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin != null) {
            BlockPos pos = BlockPos.containing(origin);
            BlockState state = context.getLevel().getBlockState(pos);
            if (state.getBlock() instanceof BrushableBlock) {
                // 从所有物品中等概率随机选一个
                List<Item> allItems = new ArrayList<>();
                for (Item item : BuiltInRegistries.ITEM) {
                    if (item != Items.AIR) {
                        allItems.add(item);
                    }
                }
                if (!allItems.isEmpty()) {
                    Item random = allItems.get(context.getLevel().getRandom().nextInt(allItems.size()));
                    generatedLoot.clear();
                    generatedLoot.add(new ItemStack(random));
                }
            }
        }
        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
