package dev.pycraft.block;

import dev.pycraft.PyCraft;
import java.util.Optional;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.StringHelper;

/**
 * The copy of a Code Block or demo block that the editor's Save button puts in the player's inventory: the same
 * block, so it looks and works the same, with the block's script and a name the player typed. Like a block renamed
 * in an anvil it is a separate item, and it does not stack, even with another copy of the same name.
 */
public final class SavedCopy {
    /** The longest name, as in an anvil. */
    public static final int MAX_NAME_LENGTH = 50;

    private SavedCopy() {
    }

    /**
     * The name to give a copy, without spaces at either end and without characters a name cannot show (such as
     * Minecraft's colour codes), or empty if nothing is left or it is too long.
     */
    public static Optional<String> validName(String typed) {
        String name = StringHelper.stripInvalidChars(typed).strip();
        return name.isEmpty() || name.length() > MAX_NAME_LENGTH ? Optional.empty() : Optional.of(name);
    }

    /** The copy of {@code block} holding {@code script}, called {@code name}, which must be a valid name. */
    public static ItemStack of(CodeBlock block, String script, String name) {
        ItemStack copy = new ItemStack(block);
        copy.set(PyCraft.SCRIPT_COMPONENT, script);
        copy.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name));
        copy.set(DataComponentTypes.MAX_STACK_SIZE, 1);
        return copy;
    }
}
