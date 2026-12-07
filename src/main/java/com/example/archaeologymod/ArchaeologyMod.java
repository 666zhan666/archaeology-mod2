package com.example.archaeologymod;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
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

    // 战利品修改器注册
    public static final DeferredRegister<Codec<? extends IGlobalLootModifier>> GLM =
            DeferredRegister.create(ForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, MODID);

    // 清空完整方块的掉落物
    public static final RegistryObject<Codec<RemoveBlockDropModifier>> REMOVE_BLOCK_DROP =
            GLM.register("remove_block_drop", () -> RemoveBlockDropModifier.CODEC);

    // 可疑沙子/沙砾考古掉随机物品
    public static final RegistryObject<Codec<RandomItemLootModifier>> RANDOM_ITEM =
            GLM.register("random_item", () -> RandomItemLootModifier.CODEC);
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
        // 新玩家首次进入世界时，背包里送一把原版刷子和一本指南书
    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && !player.level().isClientSide()) {
            CompoundTag tag = player.getPersistentData();

            if (!tag.getBoolean("archaeologymod_got_starting_brush")) {
                player.getInventory().add(new ItemStack(Items.BRUSH));
                tag.putBoolean("archaeologymod_got_starting_brush", true);
            }

            if (!tag.getBoolean("archaeologymod_got_guide_book")) {
                player.getInventory().add(createGuideBook());
                tag.putBoolean("archaeologymod_got_guide_book", true);
            }
        }
    }

    // 创建一本写好的指南书
    private ItemStack createGuideBook() {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", "考古指南");
        tag.putString("author", "考古学家");

        ListTag pages = new ListTag();
        pages.add(StringTag.valueOf("欢迎游玩无限考古模组！\n\n所有完整方块被摧毁时将不会再掉落掉落物，你需要用刷子对完整方块长按右键进行考古，才能获取对应掉落物。"));
        pages.add(StringTag.valueOf("铜、铁、金、钻石、下界合金制作的刷子各有不同的考古速度和耐久。\n\n你也可以使用铁砧给刷子附上效率附魔来提升考古速度。"));
        pages.add(StringTag.valueOf("模组还增加了两种合成配方，你现在可以用两个石头竖着放在一起来合成圆石，以及用两个深板岩竖着放在一起来合成深板岩圆石。"));
        pages.add(StringTag.valueOf("此外，对可疑的沙子或可疑的沙砾进行考古，有可能扫出整个游戏中存在的任何物品，祝你好运！"));
        tag.put("pages", pages);
        tag.putBoolean("resolved", true);

        return book;
    }
}
