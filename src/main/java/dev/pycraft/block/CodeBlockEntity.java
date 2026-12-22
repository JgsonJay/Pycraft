package dev.pycraft.block;

import dev.pycraft.PyCraft;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.component.ComponentMap;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** Holds the Python script typed into one Code Block. */
public class CodeBlockEntity extends BlockEntity {
    public static final int MAX_SCRIPT_LENGTH = 10_000;
    private static final String SCRIPT_KEY = "script";
    private static final String NAME_KEY = "CustomName";

    private final String defaultScript;
    private String script;
    /** The name of a saved copy this block was placed from, or null. */
    private Text customName;

    public CodeBlockEntity(BlockPos pos, BlockState state) {
        super(PyCraft.CODE_BLOCK_ENTITY, pos, state);
        defaultScript = ((CodeBlock) state.getBlock()).getDefaultScript();
        script = defaultScript;
    }

    public String getScript() {
        return script;
    }

    /** The name the player gave this block when saving a copy of it, or an empty string. */
    public String getCustomName() {
        return customName == null ? "" : customName.getString();
    }

    /** Cuts a script to the longest length the editor and its network packets can handle. */
    public static String limitLength(String script) {
        return script.length() > MAX_SCRIPT_LENGTH ? script.substring(0, MAX_SCRIPT_LENGTH) : script;
    }

    public void setScript(String script) {
        this.script = limitLength(script);
        markDirty();
    }

    @Override
    protected void addComponents(ComponentMap.Builder builder) {
        super.addComponents(builder);
        // For the plain Code Block an untouched starter script is left off, so such items still stack with each
        // other and with new ones. A prewritten block always writes it, as its item carries the script, and a script
        // a player changed or cleared is always written, so that it is kept.
        if (!script.equals(defaultScript) || !getCachedState().isOf(PyCraft.CODE_BLOCK)) {
            builder.add(PyCraft.SCRIPT_COMPONENT, script);
        }
        if (customName != null) {
            builder.add(DataComponentTypes.CUSTOM_NAME, customName);
        }
    }

    @Override
    protected void readComponents(ComponentsAccess components) {
        super.readComponents(components);
        script = limitLength(components.getOrDefault(PyCraft.SCRIPT_COMPONENT, defaultScript));
        customName = components.get(DataComponentTypes.CUSTOM_NAME);
    }

    @Override
    protected void writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.writeNbt(nbt, registries);
        nbt.putString(SCRIPT_KEY, script);
        if (customName != null) {
            nbt.putString(NAME_KEY, Text.Serialization.toJsonString(customName, registries));
        }
    }

    @Override
    protected void readNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registries) {
        super.readNbt(nbt, registries);
        // The data can also arrive from commands such as /data or /clone, not only from the editor.
        script = limitLength(nbt.getString(SCRIPT_KEY));
        customName = nbt.contains(NAME_KEY) ? tryParseCustomName(nbt.getString(NAME_KEY), registries) : null;
    }
}
