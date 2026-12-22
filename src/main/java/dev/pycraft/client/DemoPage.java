package dev.pycraft.client;

import java.util.List;
import java.util.Optional;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * The picture-and-words front page of a demo block, so that someone who does not know Python can use it. The words
 * are in the language file ({@code pycraft.demo.<name>.description} and {@code .how}) and the picture in
 * {@code textures/gui/demo/<name>.png}, made by tools/make_demo_pictures.py. The Matrix Quiz has number boxes for
 * its matrices instead of a picture.
 */
public record DemoPage(String name) {
    /** The blocks that have a demo page: every demo block. The plain Code Block opens straight on the editor. */
    public static final List<String> BLOCKS_WITH_PAGES = List.of("gold_trail", "countdown", "pattern", "pattern_flip",
            "pattern_rotate", "pattern_shear", "pattern_scale", "pattern_inverse", "plot_map", "matrix_quiz", "image_map");

    /** Every demo picture is 64 x 36 pixel art, enlarged 4 times. */
    public static final int PICTURE_WIDTH = 256;
    public static final int PICTURE_HEIGHT = 144;

    public static Optional<DemoPage> forBlock(String blockName) {
        return BLOCKS_WITH_PAGES.contains(blockName) ? Optional.of(new DemoPage(blockName)) : Optional.empty();
    }

    /** Whether the Overview tab shows the Matrix Quiz's number boxes (see {@link QuizInputs}) instead of a picture. */
    public boolean hasQuizBoxes() {
        return name.equals("matrix_quiz");
    }

    /** Whether the page has a "Choose image..." button that picks a picture for the script (see {@link ImageChoice}). */
    public boolean hasImageChooser() {
        return name.equals("image_map");
    }

    public static String descriptionKey(String name) {
        return "pycraft.demo." + name + ".description";
    }

    public static String howItWorksKey(String name) {
        return "pycraft.demo." + name + ".how";
    }

    public static String picturePath(String name) {
        return "textures/gui/demo/" + name + ".png";
    }

    public Text title() {
        return Text.translatable("block.pycraft." + name);
    }

    public Text description() {
        return Text.translatable(descriptionKey(name));
    }

    public Text howItWorks() {
        return Text.translatable(howItWorksKey(name));
    }

    public Identifier picture() {
        return Identifier.of("pycraft", picturePath(name));
    }
}
