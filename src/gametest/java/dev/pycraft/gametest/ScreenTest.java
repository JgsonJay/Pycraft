package dev.pycraft.gametest;

import dev.pycraft.PrewrittenScripts;
import dev.pycraft.PyCraft;
import dev.pycraft.client.AboutPage;
import dev.pycraft.client.AboutScreen;
import dev.pycraft.client.CodeEditorScreen;
import dev.pycraft.client.DemoPage;
import dev.pycraft.client.SaveCopyScreen;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmLinkScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableTextWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.util.math.BlockPos;

/**
 * Checks the mod's screens in a real game window, which the in-game tests (a server with no window) cannot: the script
 * editor, every demo page on every tab, the Save prompt, the About page and the title screen's About button. Each is
 * set up at several window sizes, from Minecraft's smallest to a large full screen, and must keep every button and
 * box on screen, not overlapping another, and draw without an error. The Save prompt's Enter button and Cancel, and
 * the About page's link, are pressed too.
 *
 * <p>Runs only with {@code ./gradlew runScreenTest}, which opens the game, runs the checks once the first screen is
 * shown, writes {@code build/screentest/screen-test-report.txt} and quits; the task fails if a check failed.
 */
public class ScreenTest implements ClientModInitializer {
    /** Window sizes in Minecraft's scaled pixels: the smallest, a laptop window, full HD at scale 4 and 2, and 1440p. */
    private static final int[][] SIZES = {{320, 240}, {427, 240}, {480, 270}, {640, 360}, {960, 540}};

    private final List<String> failures = new ArrayList<>();
    private final List<String> passed = new ArrayList<>();
    private boolean done;

    @Override
    public void onInitializeClient() {
        if (!Boolean.getBoolean("pycraft.screenTest")) {
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // once the game has finished loading and shows its first screen
            if (done || client.getOverlay() != null || client.currentScreen == null) {
                return;
            }
            done = true;
            runAll(client);
        });
    }

    private void runAll(MinecraftClient client) {
        client.options.getChatLinksPrompt().setValue(true);   // a link must ask first, never open the browser
        Screen first = client.currentScreen;
        try {
            for (int[] size : SIZES) {
                checkEditors(client, size[0], size[1]);
                checkAboutPage(client, size[0], size[1]);
                checkTitleScreen(client, size[0], size[1]);
            }
            checkSavePrompt(client);
            checkAboutLink(client, first);
        } catch (RuntimeException e) {
            failures.add("the screen test itself stopped: " + e);
        }
        String report = "Screen test: " + passed.size() + " screens and actions checked, " + failures.size()
                + " problems\n"
                + String.join("\n", failures.stream().map(failure -> "FAILED " + failure).toList()) + "\n";
        System.out.println(report);
        try {
            Files.writeString(Path.of("screen-test-report.txt"), report);
        } catch (IOException e) {
            System.out.println("could not write the report: " + e);
        }
        if (failures.isEmpty()) {
            client.scheduleStop();
        } else {
            Runtime.getRuntime().halt(1);
        }
    }

    // ---------------------------------------------------------------- the editor and the demo pages

    private void checkEditors(MinecraftClient client, int width, int height) {
        CodeEditorScreen plain = new CodeEditorScreen(BlockPos.ORIGIN, PyCraft.CODE_BLOCK_STARTER, null, "",
                "Code Block");
        check(client, plain, width, height, "Code Block editor");
        for (String block : DemoPage.BLOCKS_WITH_PAGES) {
            DemoPage demo = DemoPage.forBlock(block).orElseThrow();
            CodeEditorScreen page = new CodeEditorScreen(BlockPos.ORIGIN, PrewrittenScripts.load(block), demo, "",
                    block);
            for (String tab : List.of("Overview", "Python code", "How this works")) {
                page.init(client, width, height);
                press(page, tab);
                // at the smallest size the Matrix Quiz's number boxes overlap; the student chose to leave it
                // (2026-12-06), as nobody plays that small, so only its buttons are checked there
                boolean smallQuiz = demo.hasQuizBoxes() && tab.equals("Overview") && width == SIZES[0][0];
                check(client, page, width, height, block + ", " + tab,
                        smallQuiz ? ScreenTest::isButton : widget -> true);
            }
            if (demo.hasImageChooser()) {
                page.init(client, width, height);
                press(page, "Overview");
                press(page, "Type a matrix...");
                check(client, page, width, height, block + ", typing a matrix");
                press(page, "Back to picture");
            }
        }
    }

    // ---------------------------------------------------------------- the Save prompt

    private void checkSavePrompt(MinecraftClient client) {
        CodeEditorScreen editor = new CodeEditorScreen(BlockPos.ORIGIN, PrewrittenScripts.load("gold_trail"),
                DemoPage.forBlock("gold_trail").orElseThrow(), "", "Gold Trail");
        List<String> entered = new ArrayList<>();
        SaveCopyScreen prompt = new SaveCopyScreen(editor, "Gold Trail", entered::add);
        for (int[] size : SIZES) {
            check(client, prompt, size[0], size[1], "Save prompt");
        }
        client.setScreen(editor);
        client.setScreen(prompt);
        TextFieldWidget name = only(prompt, TextFieldWidget.class);
        ButtonWidget enter = button(prompt, "Enter");
        expect(name.getText().equals("Gold Trail"), "the Save prompt starts with the block's name");
        expect(enter.active, "Enter can be pressed with the block's own name");
        name.setText("   ");
        expect(!enter.active, "Enter cannot be pressed with a blank name");
        name.setText("x".repeat(80));
        expect(name.getText().length() == 50, "a name is cut at 50 characters, as in an anvil");
        name.setText("  My Trail ");
        enter.onPress();
        expect(entered.equals(List.of("My Trail")), "Enter gives the name without its spaces: " + entered);
        button(prompt, "Cancel").onPress();
        expect(client.currentScreen == editor, "Cancel goes back to the editor");
        client.setScreen(null);
    }

    // ---------------------------------------------------------------- the About page and the title screen

    private void checkAboutPage(MinecraftClient client, int width, int height) {
        check(client, new AboutScreen(null), width, height, "About page");
    }

    /** Clicks along the About page's lines until the repository link asks to be opened (never opening it). */
    private void checkAboutLink(MinecraftClient client, Screen back) {
        AboutScreen about = new AboutScreen(back);
        client.setScreen(about);
        boolean asked = false;
        for (int y = 32; y < 32 + 6 * 11 && !asked; y += 2) {
            for (int x = 0; x < about.width && !asked; x += 4) {
                about.mouseClicked(x, y, 0);
                asked = client.currentScreen instanceof ConfirmLinkScreen;
            }
        }
        expect(asked, "clicking the GitHub link on the About page asks before opening it");
        expect(AboutPage.load().get(2).startsWith("GitHub Repository: https://"), "the About page has the link");
        client.setScreen(back);
    }

    private void checkTitleScreen(MinecraftClient client, int width, int height) {
        TitleScreen title = new TitleScreen();
        title.init(client, width, height);
        expect(button(title, "About the mod") != null, "the title screen has the About button at " + width + " x " + height);
        // only real buttons, not the copyright line (a PressableTextWidget, itself a button): in a small window the
        // About button covers it, which the student chose to leave as it is (2026-12-02), since the game is mostly
        // played full screen
        checkLayout(title, width, height, "title screen", ScreenTest::isButton);
    }

    // ---------------------------------------------------------------- the checks

    private void check(MinecraftClient client, Screen screen, int width, int height, String what) {
        check(client, screen, width, height, what, widget -> true);
    }

    private static boolean isButton(ClickableWidget widget) {
        return widget instanceof ButtonWidget && !(widget instanceof PressableTextWidget);
    }

    /** Sets the screen up at this size, then checks the layout of the widgets it should check and draws it. */
    private void check(MinecraftClient client, Screen screen, int width, int height, String what,
            Predicate<ClickableWidget> checked) {
        String where = what + " at " + width + " x " + height;
        try {
            screen.init(client, width, height);
            checkLayout(screen, width, height, where, checked);
            DrawContext context = new DrawContext(client, client.getBufferBuilders().getEntityVertexConsumers());
            screen.render(context, width / 2, height / 2, 0);
            context.draw();
            passed.add(where + " draws");
        } catch (RuntimeException e) {
            failures.add(where + ": " + e);
        }
    }

    /** Every widget of this kind must be wholly on screen and must not overlap another. */
    private void checkLayout(Screen screen, int width, int height, String where,
            Predicate<ClickableWidget> checked) {
        List<ClickableWidget> widgets = new ArrayList<>();
        for (var child : screen.children()) {
            if (child instanceof ClickableWidget widget && widget.visible && checked.test(widget)) {
                widgets.add(widget);
            }
        }
        for (ClickableWidget widget : widgets) {
            if (widget.getX() < 0 || widget.getY() < 0 || widget.getRight() > width || widget.getBottom() > height) {
                failures.add(where + ": " + describe(widget) + " goes off the screen");
            }
        }
        for (int i = 0; i < widgets.size(); i++) {
            for (int j = i + 1; j < widgets.size(); j++) {
                ClickableWidget a = widgets.get(i);
                ClickableWidget b = widgets.get(j);
                boolean overlap = a.getX() < b.getRight() && b.getX() < a.getRight()
                        && a.getY() < b.getBottom() && b.getY() < a.getBottom();
                if (overlap) {
                    failures.add(where + ": " + describe(a) + " overlaps " + describe(b));
                }
            }
        }
    }

    private void expect(boolean condition, String check) {
        if (condition) {
            passed.add(check);
        } else {
            failures.add(check);
        }
    }

    private static String describe(ClickableWidget widget) {
        String label = widget.getMessage().getString();
        return (label.isEmpty() ? widget.getClass().getSimpleName() : "\"" + label + "\"") + " (" + widget.getX() + ", "
                + widget.getY() + ", " + widget.getWidth() + " x " + widget.getHeight() + ")";
    }

    private static void press(Screen screen, String label) {
        ButtonWidget button = button(screen, label);
        if (button == null) {
            throw new IllegalStateException("no button \"" + label + "\" on " + screen.getTitle().getString());
        }
        button.onPress();
    }

    private static ButtonWidget button(Screen screen, String label) {
        for (var child : screen.children()) {
            if (child instanceof ButtonWidget button && button.getMessage().getString().equals(label)) {
                return button;
            }
        }
        return null;
    }

    private static <T> T only(Screen screen, Class<T> type) {
        return screen.children().stream().filter(type::isInstance).map(type::cast).findFirst()
                .orElseThrow(() -> new IllegalStateException("no " + type.getSimpleName() + " on "
                        + screen.getTitle().getString()));
    }
}
