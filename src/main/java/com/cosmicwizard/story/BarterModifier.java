package com.cosmicwizard.story;

import com.cosmicwizard.Config;
import com.cosmicwizard.CosmicWizardMod;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

/** Sometimes a piglin gives you the Compass of the Dark Lord, together with the normal things (data/cosmicwizard/loot_modifiers). */
public class BarterModifier extends LootModifier {
    public static final MapCodec<BarterModifier> CODEC = RecordCodecBuilder.mapCodec(instance -> codecStart(instance).apply(instance, BarterModifier::new));

    public BarterModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(LootTable table, ObjectArrayList<ItemStack> loot, LootContext context) {
        if (context.getRandom().nextDouble() < Config.BARTER_CHANCE.get()) loot.add(new ItemStack(CosmicWizardMod.DARK_LORD_COMPASS.get()));
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
