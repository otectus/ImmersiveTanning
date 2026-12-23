package com.otectus.immersivetanning.item;

import com.otectus.immersivetanning.registry.ModDataComponents;
import com.otectus.immersivetanning.registry.ModItems;
import com.otectus.immersivetanning.work.LeatherworkJob;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * A piece taken off a Leatherworker's Bench before it was finished: the job (its materials, pattern and every accepted
 * cut, seat and stitch) travels inside this one item in {@link ModDataComponents#UNFINISHED_JOB}. Laid on any bench it
 * resumes where it stopped. It is never an ingredient and never made any other way; it does not stack.
 */
public class UnfinishedLeatherworkItem extends Item {
    public static final String KEY = "Workpiece";

    public UnfinishedLeatherworkItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static ItemStack of(LeatherworkJob job, HolderLookup.Provider registries) {
        ItemStack stack = new ItemStack(ModItems.UNFINISHED_LEATHERWORK.get());
        CompoundTag saved = job.save(registries);
        ItemStack preview = LeatherworkJob.displayCopy(job.result());
        stack.set(ModDataComponents.UNFINISHED_JOB.get(), new ModDataComponents.UnfinishedWorkpiece(
                CustomData.of(saved), preview, job.stage().name(), job.ownerName()));
        return stack;
    }

    @Nullable
    public static CompoundTag jobTag(ItemStack stack) {
        ModDataComponents.UnfinishedWorkpiece wp = stack.get(ModDataComponents.UNFINISHED_JOB.get());
        return wp == null ? null : wp.copyJobTag();
    }

    @Nullable
    public static LeatherworkJob job(ItemStack stack, HolderLookup.Provider registries) {
        CompoundTag tag = jobTag(stack);
        return tag == null ? null : LeatherworkJob.load(tag, registries);
    }

    @Override
    public Component getName(ItemStack stack) {
        ModDataComponents.UnfinishedWorkpiece wp = stack.get(ModDataComponents.UNFINISHED_JOB.get());
        if (wp != null && !wp.resultPreview().isEmpty()) {
            return Component.translatable("item.immersive_tanning.unfinished_leatherwork.of", wp.resultPreview().getHoverName());
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ModDataComponents.UnfinishedWorkpiece wp = stack.get(ModDataComponents.UNFINISHED_JOB.get());
        if (wp == null) {
            tooltip.add(Component.translatable("tooltip.immersive_tanning.workpiece.empty").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        String stage = wp.stage().toLowerCase(Locale.ROOT);
        tooltip.add(Component.translatable("tooltip.immersive_tanning.workpiece.stage",
                Component.translatable("stage.immersive_tanning.bench." + stage)).withStyle(ChatFormatting.GRAY));
        if (!wp.ownerName().isEmpty()) {
            tooltip.add(Component.translatable("tooltip.immersive_tanning.workpiece.owner", wp.ownerName()).withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.translatable("tooltip.immersive_tanning.workpiece.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
