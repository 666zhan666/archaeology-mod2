package com.example.archaeologymod;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

public class RemoveBlockDropModifier extends LootModifier {

    public static final Codec<RemoveBlockDropModifier> CODEC = RecordCodecBuilder.create(
            instance -> codecStart(instance).apply(instance, RemoveBlockDropModifier::new)
    );

    protected RemoveBlockDropModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        BlockState state = context.getParamOrNull(LootContextParams.BLOCK_STATE);
        if (state != null && !(state.getBlock() instanceof BrushableBlock)) {
            BlockPos pos = BlockPos.containing(context.getParamOrNull(LootContextParams.ORIGIN));
            if (pos != null && state.isCollisionShapeFullBlock(context.getLevel(), pos)) {
                generatedLoot.clear();
            }
        }
        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
