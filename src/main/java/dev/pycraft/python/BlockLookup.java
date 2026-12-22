package dev.pycraft.python;

/** The answer to "which block is here?": either a block id or the reason it cannot be known. */
public record BlockLookup(String blockId, String error) {
    public static BlockLookup found(String blockId) {
        return new BlockLookup(blockId, null);
    }

    public static BlockLookup failed(String error) {
        return new BlockLookup(null, error);
    }
}
