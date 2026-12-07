package com.example.archaeologymod;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BrushItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(ArchaeologyMod.MODID)
public class ArchaeologyMod {

    public static final String MODID = "archaeologymod";

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    // 战利品修改器注册（用于清空完整方块的掉落物）
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> GLM =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MODID);

    public static final RegistryObject<Codec<RemoveBlockDropModifier>> REMOVE_BLOCK_DROP =
            GLM.register("remove_block_drop", () -> RemoveBlockDropModifier.CODEC);

    // 四种新刷子（原版耐久 64）
    public static final RegistryObject<Item> IRON_BRUSH =
            ITEMS.register("iron_brush",
                    () -> new BrushItem(new Item.Properties().durability(128)));

    public static final RegistryObject<Item> DIAMOND_BRUSH =
            ITEMS.register("diamond_brush",
                    () -> new BrushItem(new Item.Properties().durability(192)));

    public static final RegistryObject<Item> NETHERITE_BRUSH =
            ITEMS.register("netherite_brush",
                    () -> new BrushItem(new Item.Properties().durability(256)));

    public static final RegistryObject<Item> GOLDEN_BRUSH =
            ITEMS.register("golden_brush",
                    () -> new BrushItem(new Item.Properties().durability(32)));

    public ArchaeologyMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(modEventBus);
        GLM.register(modEventBus);
        modEventBus.addListener(this::addToCreativeTab);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(new ItemStack(IRON_BRUSH.get()));
            event.accept(new ItemStack(DIAMOND_BRUSH.get()));
            event.accept(new ItemStack(NETHERITE_BRUSH.get()));
            event.accept(new ItemStack(GOLDEN_BRUSH.get()));
        }
    }

    // 新玩家首次进入世界时，背包里送一把原版刷子
    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && !player.level().isClientSide()) {
            CompoundTag tag = player.getPersistentData();
            if (!tag.getBoolean("archaeologymod_got_starting_brush")) {
                player.getInventory().add(new ItemStack(Items.BRUSH));
                tag.putBoolean("archaeologymod_got_starting_brush", true);
            }
        }
    }
}
