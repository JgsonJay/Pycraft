package dev.pycraft.client;

import dev.pycraft.block.CodeBlockEntity;
import dev.pycraft.network.RunScriptPayload;
import dev.pycraft.network.SaveCopyPayload;
import dev.pycraft.network.SaveScriptPayload;
import dev.pycraft.network.StopScriptPayload;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.util.Window;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/**
 * The screen of a Code Block, laid out like the command block screen: plain title, large text areas, and buttons along
 * the bottom. The plain Code Block shows only the script editor with its console. A demo block with a {@link DemoPage}
 * opens on an Overview tab (a picture and a description) and has Python code and How this works tabs; Run, Stop, Done
 * and Cancel are along the bottom on every tab and do the same thing on each. The Matrix Quiz's Overview tab has
 * number boxes for its three matrices instead of a picture; what is typed there goes into the script on Run or Done.
 */
public class CodeEditorScreen extends Screen {
    private static final int MARGIN = 20;
    private static final int BUTTON_HEIGHT = 20;
    private static final int LABEL_HEIGHT = 12;
    private static final int TAB_WIDTH = 100;
    private static final int GAP = 4;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFA0A0A0;
    private static final int BLACK = 0xFF000000;
    private static final int RED = 0xFFFF5555;
    private static final int BOX_EDGE = 0xFFE0E0E0;
    private static final int BOX_WIDTH = 44;
    private static final int BOX_HEIGHT = 18;

    private enum Tab {
        OVERVIEW("pycraft.editor.tab.overview"),
        CODE("pycraft.editor.tab.code"),
        HOW("pycraft.editor.tab.how");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    private final BlockPos pos;
    private final DemoPage demo;
    /** The name the Save prompt starts with: the block's own, or the one it was saved under. */
    private final String saveName;
    private String scriptText;
    private String consoleText = "";
    private boolean running;
    private boolean ranOnce;
    private Tab tab;

    /** The numbers in the quiz's boxes, kept while tabs change; null if this is not the quiz or the script lost its matrix lines. */
    private Map<String, List<String>> quizEntries;
    /** Why Run or Done did nothing, shown in the status line until the boxes change. */
    private Text quizProblem;
    private final Map<String, List<TextFieldWidget>> quizBoxes = new LinkedHashMap<>();
    private int quizStatusTop;

    /** What happened when a picture was last chosen, shown in the status line until Run. */
    private Text imageMessage;
    private boolean imageMessageIsProblem;
    /** True while the file chooser is open, so a second one is not opened. */
    private boolean choosingImage;
    /** True while Image Map's Overview tab shows the boxes of the player's own matrix instead of the picture. */
    private boolean typingMatrix;
    /** Image Map's buttons that run the script for one version of the picture each. */
    private final List<ButtonWidget> imageRunButtons = new ArrayList<>();

    private ConsoleWidget console;
    private ButtonWidget runButton;
    private ButtonWidget stopButton;
    private int contentTop;

    /**
     * The screen of a block; with a demo page it opens on the Overview tab, else on the script editor.
     *
     * @param customName the name of the saved copy the block was placed from, shown as the title, or empty
     * @param blockName the block's own name, such as Gold Trail
     */
    public CodeEditorScreen(BlockPos pos, String initialScript, DemoPage demo, String customName, String blockName) {
        super(!customName.isEmpty() ? Text.literal(customName)
                : demo != null ? demo.title() : Text.translatable("pycraft.editor.title"));
        this.pos = pos;
        this.demo = demo;
        this.saveName = !customName.isEmpty() ? customName : blockName;
        this.scriptText = initialScript;
        this.tab = demo != null ? Tab.OVERVIEW : Tab.CODE;
        readQuizEntries();
    }

    private boolean isQuiz() {
        return demo != null && demo.hasQuizBoxes();
    }

    /**
     * The matrices the Overview tab has number boxes for: the quiz's three, Image Map's own matrix while the player
     * is typing it, or null when the tab shows a picture.
     */
    private List<String> boxMatrices() {
        if (isQuiz()) {
            return QuizInputs.MATRICES;
        }
        return demo != null && demo.hasImageChooser() && typingMatrix ? ImageChoice.CUSTOM_MATRIX : null;
    }

    /** Fills the boxes from the script, as it may have been changed on the Python code tab. */
    private void readQuizEntries() {
        List<String> matrices = boxMatrices();
        quizEntries = matrices == null ? null : QuizInputs.read(scriptText, matrices).map(LinkedHashMap::new).orElse(null);
    }

    /**
     * Writes the boxes into the script, if the Overview tab is showing number boxes. Returns false, and says why on the status
     * line, if a box does not hold a number.
     */
    private boolean applyQuizEntries() {
        if (boxMatrices() == null || tab != Tab.OVERVIEW || quizEntries == null) {
            return true;
        }
        if (!QuizInputs.problems(quizEntries).isEmpty()) {
            quizProblem = Text.translatable("pycraft.quiz.not_a_number");
            return false;
        }
        scriptText = QuizInputs.write(scriptText, quizEntries);
        return true;
    }

    public boolean isEditing(BlockPos otherPos) {
        return pos.equals(otherPos);
    }

    @Override
    protected void init() {
        console = null;
        quizBoxes.clear();
        int buttonsTop = height - MARGIN - BUTTON_HEIGHT;
        int contentLeft = MARGIN;
        int contentRight = width - MARGIN;
        contentTop = 2 * MARGIN + LABEL_HEIGHT;
        if (demo != null) {
            contentRight -= TAB_WIDTH + 2 * GAP;
            contentTop = MARGIN + LABEL_HEIGHT + descriptionLines(contentRight - contentLeft).size() * textRenderer.fontHeight
                    + 2 * GAP;
            addTabButtons(contentRight + 2 * GAP);
        }
        int contentWidth = contentRight - contentLeft;
        int contentBottom = buttonsTop - 2 * GAP;
        switch (tab) {
            case CODE -> addCodeEditor(contentLeft, contentWidth, contentBottom);
            case HOW -> {
                ConsoleWidget howItWorks = new ConsoleWidget(textRenderer, contentLeft, contentTop, contentWidth,
                        contentBottom - contentTop, Text.empty());
                howItWorks.setText(demo.howItWorks().getString());
                addDrawableChild(howItWorks);
            }
            case OVERVIEW -> {
                if (demo.hasImageChooser()) {
                    // above the picture, apart from the Run buttons: swaps the picture for the matrix boxes and back
                    addDrawableChild(ButtonWidget.builder(
                            Text.translatable(typingMatrix ? "pycraft.image.show_picture" : "pycraft.image.type_matrix"),
                            pressed -> showMatrixBoxes(!typingMatrix))
                            .dimensions(contentLeft + (contentWidth - TAB_WIDTH) / 2, contentTop, TAB_WIDTH, BUTTON_HEIGHT)
                            .build());
                    contentTop += BUTTON_HEIGHT + 2 * GAP;
                }
                if (boxMatrices() != null && quizEntries != null) {
                    addQuizBoxes(contentLeft, contentWidth);
                }
                // the picture (or the quiz's labels), and the status line, are drawn in render()
            }
        }
        addBottomButtons(buttonsTop);
    }

    private void addTabButtons(int left) {
        int top = MARGIN;
        for (Tab each : Tab.values()) {
            ButtonWidget button = addDrawableChild(ButtonWidget.builder(Text.translatable(each.label), pressed -> {
                if (!applyQuizEntries()) {
                    return;
                }
                tab = each;
                if (tab == Tab.OVERVIEW) {
                    readQuizEntries();
                }
                clearAndInit();
            }).dimensions(left, top, TAB_WIDTH, BUTTON_HEIGHT).build());
            // the open tab shows as pressed
            button.active = each != tab;
            top += BUTTON_HEIGHT + GAP;
        }
        if (demo.hasImageChooser()) {
            ButtonWidget choose = addDrawableChild(ButtonWidget.builder(Text.translatable("pycraft.image.choose"),
                    pressed -> chooseImage()).dimensions(left, top + 2 * GAP, TAB_WIDTH, BUTTON_HEIGHT).build());
            choose.active = !choosingImage;
            imageRunButtons.clear();
            top += 2 * GAP + BUTTON_HEIGHT + 2 * GAP;      // under Choose image..., with the same space above
            // four more buttons: on a small window they are made shorter so that they end above Run and Stop
            int room = height - MARGIN - BUTTON_HEIGHT - 2 * GAP - top;
            int step = Math.min(BUTTON_HEIGHT + GAP, room / ImageChoice.SHOWS.size());
            for (String show : ImageChoice.SHOWS) {
                imageRunButtons.add(addDrawableChild(ButtonWidget.builder(
                        Text.translatable("pycraft.image.run." + show), pressed -> runShowing(show))
                        .dimensions(left, top, TAB_WIDTH, step - GAP).build()));
                top += step;
            }
        }
    }

    /** Switches Image Map's Overview tab between its picture and the boxes of the player's own matrix. */
    private void showMatrixBoxes(boolean show) {
        if (!applyQuizEntries()) {
            return;
        }
        typingMatrix = show;
        tab = Tab.OVERVIEW;
        quizProblem = null;
        readQuizEntries();
        clearAndInit();
    }

    /** Sets the Image Map script to put one version of the picture on maps, then runs it. */
    private void runShowing(String show) {
        if (!applyQuizEntries()) {
            return;
        }
        scriptText = ImageChoice.withShow(scriptText, show);
        run();
    }

    /**
     * Opens the computer's own file chooser for a PNG or JPG, on its own thread so that the game keeps drawing and
     * answering while it is open. Fullscreen would hide the chooser, so the game leaves fullscreen until a picture is
     * chosen or the chooser is closed. The chosen picture is copied into the scripts folder and the script's IMAGE
     * line set to it.
     */
    private void chooseImage() {
        if (choosingImage || client == null) {
            return;
        }
        choosingImage = true;
        Window window = client.getWindow();
        boolean wasFullscreen = window.isFullscreen();
        if (wasFullscreen) {
            setFullscreen(window, false);
        }
        imageMessage = Text.translatable("pycraft.image.choosing");
        imageMessageIsProblem = false;
        clearAndInit();
        String title = Text.translatable("pycraft.image.chooser_title").getString();
        String filter = Text.translatable("pycraft.image.chooser_filter").getString();
        Thread chooser = new Thread(() -> {
            String chosen = openFileChooser(title, filter);
            client.execute(() -> {
                choosingImage = false;
                if (wasFullscreen && !window.isFullscreen()) {
                    setFullscreen(window, true);
                }
                useChosenImage(chosen);
            });
        }, "PyCraft image chooser");
        chooser.setDaemon(true);
        chooser.start();
    }

    /** Switches fullscreen as the F11 key does, keeping the game's own option in step. */
    private void setFullscreen(Window window, boolean fullscreen) {
        window.toggleFullscreen();
        client.options.getFullscreen().setValue(fullscreen);
    }

    /** The path of the PNG or JPG the player chose, or null if they closed the chooser. Waits until it closes. */
    private static String openFileChooser(String title, String filter) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer patterns = stack.mallocPointer(3);
            patterns.put(stack.UTF8("*.png")).put(stack.UTF8("*.jpg")).put(stack.UTF8("*.jpeg")).flip();
            return TinyFileDialogs.tinyfd_openFileDialog(title, null, patterns, filter, false);
        }
    }

    private void useChosenImage(String chosen) {
        imageMessage = null;
        if (chosen != null) {
            try {
                String name = ImageChoice.copyIntoScripts(Path.of(chosen),
                        FabricLoader.getInstance().getGameDir().resolve("pycraft"));
                scriptText = ImageChoice.withImage(scriptText, name);
                imageMessage = Text.translatable("pycraft.image.chosen", name.substring(name.indexOf('/') + 1));
                imageMessageIsProblem = false;
            } catch (IOException problem) {
                imageMessage = Text.literal(problem.getMessage());
                imageMessageIsProblem = true;
            }
            ranOnce = false;
        }
        if (client != null && client.currentScreen == this) {
            clearAndInit();      // the player may have closed this screen while the chooser was open
        }
    }

    /** Three groups side by side, one per matrix: a label (drawn in render) over a 2 x 2 grid of number boxes. */
    private void addQuizBoxes(int left, int width) {
        List<String> matrices = boxMatrices();
        int groupWidth = width / matrices.size();
        int gridTop = contentTop + 2 * textRenderer.fontHeight + 2 * GAP;
        for (int group = 0; group < matrices.size(); group++) {
            String matrix = matrices.get(group);
            int gridLeft = left + group * groupWidth + (groupWidth - 2 * BOX_WIDTH - GAP) / 2;
            List<TextFieldWidget> boxes = new ArrayList<>();
            for (int place = 0; place < 4; place++) {
                int boxLeft = gridLeft + (place % 2) * (BOX_WIDTH + GAP);
                int boxTop = gridTop + (place / 2) * (BOX_HEIGHT + GAP);
                TextFieldWidget box = new TextFieldWidget(textRenderer, boxLeft, boxTop, BOX_WIDTH, BOX_HEIGHT,
                        Text.translatable("pycraft.quiz.box", matrix, place / 2 + 1, place % 2 + 1));
                box.setMaxLength(QuizInputs.MAX_LENGTH);
                box.setText(quizEntries.get(matrix).get(place).trim());
                int index = place;
                box.setChangedListener(text -> {
                    List<String> numbers = new ArrayList<>(quizEntries.get(matrix));
                    numbers.set(index, text);
                    quizEntries.put(matrix, List.copyOf(numbers));
                    quizProblem = null;
                    box.setEditableColor(QuizInputs.isNumber(text) ? WHITE : RED);
                });
                box.setEditableColor(QuizInputs.isNumber(box.getText()) ? WHITE : RED);
                boxes.add(addDrawableChild(box));
            }
            quizBoxes.put(matrix, boxes);
        }
        if (!quizBoxes.isEmpty()) {
            setInitialFocus(quizBoxes.get(matrices.get(0)).get(0));
        }
        quizStatusTop = gridTop + 2 * BOX_HEIGHT + GAP + 3 * GAP;
    }

    private void addCodeEditor(int left, int width, int bottom) {
        int consoleHeight = Math.max(40, (bottom - contentTop - LABEL_HEIGHT) * 2 / 5);
        int consoleTop = bottom - consoleHeight;
        int scriptHeight = Math.max(40, consoleTop - LABEL_HEIGHT - 2 * GAP - contentTop);

        ScriptEditBox scriptBox = new ScriptEditBox(textRenderer, left, contentTop, width, scriptHeight,
                Text.translatable("pycraft.editor.script.placeholder"));
        scriptBox.setMaxLength(CodeBlockEntity.MAX_SCRIPT_LENGTH);
        scriptBox.setText(scriptText);
        scriptBox.setChangeListener(text -> scriptText = text);
        addDrawableChild(scriptBox);
        setInitialFocus(scriptBox);

        console = new ConsoleWidget(textRenderer, left, consoleTop, width, consoleHeight,
                Text.translatable("pycraft.editor.console.placeholder"));
        console.setText(consoleText);
        addDrawableChild(console);
    }

    private void addBottomButtons(int top) {
        int buttonWidth = (width - 2 * MARGIN - 4 * GAP) / 5;
        runButton = addDrawableChild(ButtonWidget.builder(Text.translatable("pycraft.editor.run"), button -> run())
                .dimensions(MARGIN, top, buttonWidth, BUTTON_HEIGHT).build());
        stopButton = addDrawableChild(ButtonWidget.builder(Text.translatable("pycraft.editor.stop"), button -> stop())
                .dimensions(MARGIN + buttonWidth + GAP, top, buttonWidth, BUTTON_HEIGHT).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("pycraft.editor.save"), button -> askForSaveName())
                .dimensions(MARGIN + 2 * (buttonWidth + GAP), top, buttonWidth, BUTTON_HEIGHT).build());
        addDrawableChild(ButtonWidget.builder(ScreenTexts.DONE, button -> saveAndClose())
                .dimensions(MARGIN + 3 * (buttonWidth + GAP), top, buttonWidth, BUTTON_HEIGHT).build());
        addDrawableChild(ButtonWidget.builder(ScreenTexts.CANCEL, button -> close())
                .dimensions(MARGIN + 4 * (buttonWidth + GAP), top, buttonWidth, BUTTON_HEIGHT).build());
        updateButtons();
    }

    public void showOutput(String output, boolean finished) {
        consoleText = output;
        if (console != null) {
            console.setText(output);
        }
        if (finished) {
            running = false;
            updateButtons();
        }
    }

    private void run() {
        if (!applyQuizEntries()) {
            return;
        }
        imageMessage = null;
        running = true;
        ranOnce = true;
        showOutput("", false);
        updateButtons();
        ClientPlayNetworking.send(new RunScriptPayload(pos, scriptText));
    }

    private void stop() {
        ClientPlayNetworking.send(new StopScriptPayload());
        if (ScriptStatus.didNotStart(consoleText)) {
            // the other script is being stopped, so this one can now be run
            ranOnce = false;
            showOutput("", false);
        }
    }

    /**
     * Asks for a name, then saves the script into the block and puts a copy of the block, with the script and that
     * name, in the player's inventory. The screen closes, so the copy can be seen in the hotbar.
     */
    private void askForSaveName() {
        if (!applyQuizEntries()) {
            return;
        }
        client.setScreen(new SaveCopyScreen(this, saveName, name -> {
            ClientPlayNetworking.send(new SaveCopyPayload(pos, scriptText, name));
            client.setScreen(null);
        }));
    }

    private void saveAndClose() {
        if (!applyQuizEntries()) {
            return;
        }
        ClientPlayNetworking.send(new SaveScriptPayload(pos, scriptText));
        close();
    }

    private void updateButtons() {
        if (runButton == null) {
            return;
        }
        runButton.active = !running;
        boolean pictureChosen = ImageChoice.chosen(scriptText).isPresent();
        for (ButtonWidget imageRun : imageRunButtons) {
            imageRun.active = !running && !choosingImage && pictureChosen;
        }
        // Always enabled: a script keeps running after this screen is closed, and a reopened
        // screen has no way to know that it is still going.
        stopButton.active = true;
    }

    private List<OrderedText> descriptionLines(int width) {
        return textRenderer.wrapLines(demo.description(), width);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawTextWithShadow(textRenderer, title, MARGIN, MARGIN, WHITE);
        if (demo == null) {
            context.drawTextWithShadow(textRenderer, Text.translatable("pycraft.editor.console"), MARGIN,
                    console.getY() - LABEL_HEIGHT, GREY);
            return;
        }
        int contentWidth = width - 2 * MARGIN - TAB_WIDTH - 2 * GAP;
        int y = MARGIN + LABEL_HEIGHT;
        // outlined in black, as glow-ink signs are, so it stays readable over bright blocks such as white concrete
        for (OrderedText line : descriptionLines(contentWidth)) {
            textRenderer.drawWithOutline(line, MARGIN, y, GREY, BLACK, context.getMatrices().peek().getPositionMatrix(),
                    context.getVertexConsumers(), LightmapTextureManager.MAX_LIGHT_COORDINATE);
            y += textRenderer.fontHeight;
        }
        context.draw();
        if (tab == Tab.CODE && console != null) {
            context.drawTextWithShadow(textRenderer, Text.translatable("pycraft.editor.console"), MARGIN,
                    console.getY() - LABEL_HEIGHT, GREY);
        } else if (tab == Tab.OVERVIEW && boxMatrices() != null) {
            renderQuiz(context, contentWidth);
        } else if (tab == Tab.OVERVIEW) {
            renderOverview(context, contentWidth);
        }
    }

    /** The label over each matrix's boxes, square brackets around each grid, and the status line under them. */
    private void renderQuiz(DrawContext context, int contentWidth) {
        List<String> matrices = boxMatrices();
        String texts = isQuiz() ? "pycraft.quiz." : "pycraft.image.";
        if (quizBoxes.isEmpty()) {
            drawCentred(context, Text.translatable(texts + "script_changed"), contentWidth, contentTop, GREY);
            drawCentred(context, status(contentWidth), contentWidth, contentTop + 2 * textRenderer.fontHeight, WHITE);
            return;
        }
        int groupWidth = contentWidth / matrices.size();
        for (int group = 0; group < matrices.size(); group++) {
            String matrix = matrices.get(group);
            int groupLeft = MARGIN + group * groupWidth;
            int y = contentTop;
            for (OrderedText line : textRenderer.wrapLines(Text.translatable(texts + matrix), groupWidth - GAP)) {
                context.drawTextWithShadow(textRenderer, line, groupLeft + (groupWidth - textRenderer.getWidth(line)) / 2, y, WHITE);
                y += textRenderer.fontHeight;
            }
            List<TextFieldWidget> boxes = quizBoxes.get(matrix);
            int left = boxes.get(0).getX() - GAP;
            int right = boxes.get(1).getX() + BOX_WIDTH + GAP;
            int top = boxes.get(0).getY() - 2;
            int bottom = boxes.get(2).getY() + BOX_HEIGHT + 2;
            // a square bracket on each side, as a matrix is written
            context.fill(left - 1, top, left, bottom, BOX_EDGE);
            context.fill(left - 1, top, left + 3, top + 1, BOX_EDGE);
            context.fill(left - 1, bottom - 1, left + 3, bottom, BOX_EDGE);
            context.fill(right, top, right + 1, bottom, BOX_EDGE);
            context.fill(right - 3, top, right + 1, top + 1, BOX_EDGE);
            context.fill(right - 3, bottom - 1, right + 1, bottom, BOX_EDGE);
        }
        boolean problem = quizProblem != null || imageMessage != null && imageMessageIsProblem;
        Text line = quizProblem != null ? quizProblem : imageMessage != null ? imageMessage : status(contentWidth);
        drawCentred(context, line, contentWidth, quizStatusTop, problem ? RED : WHITE);
        if (!isQuiz()) {
            int y = quizStatusTop + textRenderer.fontHeight + 2 * GAP;
            for (OrderedText hint : textRenderer.wrapLines(Text.translatable("pycraft.image.matrix_hint"), contentWidth)) {
                context.drawTextWithShadow(textRenderer, hint, MARGIN + (contentWidth - textRenderer.getWidth(hint)) / 2, y, GREY);
                y += textRenderer.fontHeight;
            }
        }
    }

    private void drawCentred(DrawContext context, Text text, int contentWidth, int top, int colour) {
        int textWidth = Math.min(textRenderer.getWidth(text), contentWidth);
        context.drawTextWithShadow(textRenderer, text, MARGIN + (contentWidth - textWidth) / 2, top, colour);
    }

    /** The picture, as large as fits, centred, with a line under it saying what the script is doing. */
    private void renderOverview(DrawContext context, int contentWidth) {
        int buttonsTop = height - MARGIN - BUTTON_HEIGHT;
        int available = buttonsTop - 2 * GAP - LABEL_HEIGHT - contentTop;
        float scale = Math.min((float) contentWidth / DemoPage.PICTURE_WIDTH, (float) available / DemoPage.PICTURE_HEIGHT);
        scale = Math.min(scale, 2.0f);
        int pictureWidth = Math.round(DemoPage.PICTURE_WIDTH * scale);
        int pictureHeight = Math.round(DemoPage.PICTURE_HEIGHT * scale);
        int left = MARGIN + (contentWidth - pictureWidth) / 2;
        context.drawTexture(demo.picture(), left, contentTop, pictureWidth, pictureHeight, 0, 0,
                DemoPage.PICTURE_WIDTH, DemoPage.PICTURE_HEIGHT, DemoPage.PICTURE_WIDTH, DemoPage.PICTURE_HEIGHT);
        Text status = imageMessage != null ? imageMessage : status(contentWidth);
        drawCentred(context, status, contentWidth, contentTop + pictureHeight + GAP, imageMessageIsProblem && imageMessage != null ? RED : WHITE);
    }

    /**
     * What the script is doing, in a line no wider than {@code maxWidth}, for the Overview tab, where the console is
     * not shown.
     */
    private Text status(int maxWidth) {
        if (running) {
            return Text.translatable("pycraft.editor.status.running");
        }
        if (!ranOnce) {
            if (demo != null && demo.hasImageChooser()) {
                return ImageChoice.chosen(scriptText).map(name -> Text.translatable("pycraft.image.ready",
                        name.substring(name.indexOf('/') + 1))).orElse(Text.translatable("pycraft.image.none"));
            }
            return Text.translatable("pycraft.editor.status.ready");
        }
        if (ScriptStatus.didNotStart(consoleText)) {
            return Text.translatable("pycraft.editor.status.not_started");
        }
        String error = ScriptStatus.firstErrorLine(consoleText);
        if (error != null) {
            return Text.translatable("pycraft.editor.status.error", textRenderer.trimToWidth(error, 160));
        }
        if (ScriptStatus.wasStopped(consoleText)) {
            return Text.translatable("pycraft.editor.status.stopped");
        }
        // one short message is shown here, so the player need not go to the Python code tab for it
        String onlyLine = ScriptStatus.onlyLine(consoleText);
        if (onlyLine != null) {
            Text finishedWithLine = Text.translatable("pycraft.editor.status.finished_with_line", onlyLine);
            if (textRenderer.getWidth(finishedWithLine) <= maxWidth) {
                return finishedWithLine;
            }
        }
        return Text.translatable(ScriptStatus.printedSomething(consoleText) ? "pycraft.editor.status.finished_with_output"
                : "pycraft.editor.status.finished");
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
