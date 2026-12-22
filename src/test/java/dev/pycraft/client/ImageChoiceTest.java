package dev.pycraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.pycraft.PrewrittenScripts;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImageChoiceTest {
    @Test
    void onlyPngAndJpgNamesArePictures() {
        for (String name : new String[] {"cat.png", "Cat.PNG", "photo.jpg", "photo.JPEG"}) {
            assertTrue(ImageChoice.isPictureName(name), name);
        }
        for (String name : new String[] {"cat.gif", "notes.txt", "png", "cat.png.zip"}) {
            assertFalse(ImageChoice.isPictureName(name), name);
        }
    }

    @Test
    void theCopysNameIsSafeBetweenPythonQuotes() {
        assertEquals("my_cat__1_.png", ImageChoice.safeName("my cat (1).PNG"));
        assertEquals("picture.jpg", ImageChoice.safeName(".jpg"));
        assertEquals("a_b_c.jpeg", ImageChoice.safeName("a\"b'c.jpeg"));
        assertEquals(40 + ".png".length(), ImageChoice.safeName("x".repeat(100) + ".png").length());
    }

    @Test
    void choosingAPictureSetsTheScriptsImageLine() {
        String script = PrewrittenScripts.load("image_map");
        assertEquals(Optional.empty(), ImageChoice.chosen(script), "no picture chosen yet");
        String chosen = ImageChoice.withImage(script, "images/cat.png");
        assertEquals(Optional.of("images/cat.png"), ImageChoice.chosen(chosen));
        assertEquals(Optional.of("images/dog.jpg"), ImageChoice.chosen(ImageChoice.withImage(chosen, "images/dog.jpg")),
                "choosing again replaces the picture");
    }

    @Test
    void eachRunButtonSetsTheScriptsShowLineAndKeepsTheRest() {
        String script = PrewrittenScripts.load("image_map");
        assertTrue(script.contains("\nSHOW = \"original\""), "the script shows the original until a button says otherwise");
        for (String show : ImageChoice.SHOWS) {
            String changed = ImageChoice.withShow(script, show);
            assertTrue(changed.contains("\nSHOW = \"" + show + "\""), show);
            assertEquals(script.lines().count(), changed.lines().count(), "only the SHOW line changes");
            assertTrue(show.equals("original") || changed.contains("if SHOW == \"" + show + "\":"),
                    "the script handles " + show);
        }
        assertThrows(IllegalArgumentException.class, () -> ImageChoice.withShow(script, "upside down"));
    }

    /** The server reads which version was run from the SHOW line, for the Image Map's advancements. */
    @Test
    void theVersionToShowIsReadBackFromTheScript() {
        String script = PrewrittenScripts.load("image_map");
        assertEquals(Optional.of("original"), ImageChoice.show(script));
        for (String show : ImageChoice.SHOWS) {
            assertEquals(Optional.of(show), ImageChoice.show(ImageChoice.withShow(script, show)));
        }
        assertEquals(Optional.empty(), ImageChoice.show("print('no SHOW line here')"));
    }

    @Test
    void theCustomMatrixStartsAsTheIdentityAndTheNumberBoxesWriteItIntoTheScript() {
        String script = PrewrittenScripts.load("image_map");
        assertEquals(Optional.of(java.util.Map.of("M", java.util.List.of("1", "0", "0", "1"))),
                QuizInputs.read(script, ImageChoice.CUSTOM_MATRIX));
        String typed = QuizInputs.write(script, java.util.Map.of("M", java.util.List.of("0", "-1", "1/2", " 0.5 ")));
        assertTrue(typed.contains("\nM = np.array([[0, -1],\n              [1/2, 0.5]])\n"), typed);
        assertEquals(script.lines().count(), typed.lines().count(), "only the M lines change");
        assertEquals("custom", ImageChoice.SHOWS.get(ImageChoice.SHOWS.size() - 1), "Run: custom is the last button");
    }

    @Test
    void aPictureIsCopiedIntoTheImagesFolderOfTheScriptsFolder(@TempDir Path folder) throws IOException {
        Path picture = folder.resolve("My Photo.png");
        ImageIO.write(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), "png", picture.toFile());
        Path scripts = folder.resolve("pycraft");
        assertEquals("images/My_Photo.png", ImageChoice.copyIntoScripts(picture, scripts));
        assertEquals(Files.size(picture), Files.size(scripts.resolve("images/My_Photo.png")));
    }

    @Test
    void aFileThatIsNotAReadablePictureIsRefusedWithAReason(@TempDir Path folder) throws IOException {
        Path fake = Files.writeString(folder.resolve("fake.png"), "not really a picture");
        IOException notAPicture = assertThrows(IOException.class, () -> ImageChoice.copyIntoScripts(fake, folder));
        assertEquals("fake.png is not a picture Minecraft can read.", notAPicture.getMessage());
        Path text = Files.writeString(folder.resolve("notes.txt"), "hello");
        assertTrue(assertThrows(IOException.class, () -> ImageChoice.copyIntoScripts(text, folder)).getMessage()
                .startsWith("Choose a PNG or JPG picture"));
        assertFalse(Files.exists(folder.resolve("images/fake.png")), "nothing is copied");
    }
}
