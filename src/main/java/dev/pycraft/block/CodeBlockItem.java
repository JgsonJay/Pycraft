package dev.pycraft.block;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.tooltip.TooltipType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * The item of a Code Block. Its tooltip says what the block does and what to do with it, so that someone new to
 * the mod can tell from the inventory alone; the text is in the language file under {@code tooltip.pycraft.<name>}.
 */
public class CodeBlockItem extends BlockItem {
    private final String name;
    private final boolean prewritten;

    public CodeBlockItem(Block block, Settings settings, String name, boolean prewritten) {
        super(block, settings);
        this.name = name;
        this.prewritten = prewritten;
    }

    @Override
    public void appendTooltip(ItemStack stack, TooltipContext context, List<Text> tooltip, TooltipType type) {
        super.appendTooltip(stack, context, tooltip, type);
        tooltip.add(Text.translatable("tooltip.pycraft." + name + ".what").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.pycraft." + name + ".how").formatted(Formatting.GRAY));
        if (prewritten) {
            tooltip.add(Text.translatable("tooltip.pycraft.prewritten").formatted(Formatting.DARK_GRAY));
        }
    }
}
