package dev.pycraft;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.scoreboard.ScoreHolder;
import net.minecraft.scoreboard.ScoreboardCriterion;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.ServerScoreboard;
import net.minecraft.scoreboard.number.BlankNumberFormat;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

/**
 * The guide on the right of the screen, in the scoreboard's sidebar: a title, then the objective a player should
 * do next, in the style of Hypixel SkyBlock. The guide belongs to the world: how far it has got is kept in the
 * world's scoreboard, so it is remembered after leaving, and every player in the world sees the same objective.
 */
public final class GuideScoreboard {
    /** The scoreboard objective that holds the guide's lines. */
    public static final String OBJECTIVE = "pycraft_guide";
    /** A scoreboard objective that is never shown, holding which of {@link #OBJECTIVES} the world is on. */
    public static final String PROGRESS_OBJECTIVE = "pycraft_guide_step";
    private static final String PROGRESS_HOLDER = "pycraft_guide_progress";
    public static final String TITLE_KEY = "pycraft.guide.title";
    public static final String HEADING_KEY = "pycraft.guide.heading";

    /** The first objective, one language key per line, so the sidebar stays narrow. */
    public static final List<String> FIRST_OBJECTIVE_KEYS = List.of("pycraft.guide.first.line1",
            "pycraft.guide.first.line2");
    /** The second objective: write and run a first script. */
    public static final List<String> SECOND_OBJECTIVE_KEYS = List.of("pycraft.guide.second.line1",
            "pycraft.guide.second.line2", "pycraft.guide.second.line3");
    /** The third objective: try the first demo blocks. */
    public static final List<String> THIRD_OBJECTIVE_KEYS = List.of("pycraft.guide.third.line1",
            "pycraft.guide.third.line2");
    /** The fourth objective: try the Pattern blocks. */
    public static final List<String> FOURTH_OBJECTIVE_KEYS = List.of("pycraft.guide.fourth.line1",
            "pycraft.guide.fourth.line2");
    /** The fifth objective: answer the Matrix Quiz. */
    public static final List<String> FIFTH_OBJECTIVE_KEYS = List.of("pycraft.guide.fifth.line1",
            "pycraft.guide.fifth.line2");
    /** The sixth objective: a picture of the player's own on maps. */
    public static final List<String> SIXTH_OBJECTIVE_KEYS = List.of("pycraft.guide.sixth.line1",
            "pycraft.guide.sixth.line2");
    /** The seventh objective: every advancement on the PyCraft tab, the secret ones too. */
    public static final List<String> SEVENTH_OBJECTIVE_KEYS = List.of("pycraft.guide.seventh.line1",
            "pycraft.guide.seventh.line2");
    /** Shown once every objective is done; nothing finishes it. */
    public static final List<String> ALL_DONE_KEYS = List.of("pycraft.guide.done.line1", "pycraft.guide.done.line2",
            "pycraft.guide.done.line3");
    /** Every objective in order, then the closing lines; the guide moves on when the current objective is done. */
    public static final List<List<String>> OBJECTIVES = List.of(FIRST_OBJECTIVE_KEYS, SECOND_OBJECTIVE_KEYS,
            THIRD_OBJECTIVE_KEYS, FOURTH_OBJECTIVE_KEYS, FIFTH_OBJECTIVE_KEYS,
            SIXTH_OBJECTIVE_KEYS, SEVENTH_OBJECTIVE_KEYS, ALL_DONE_KEYS);

    /**
     * The font that draws each objective's icon. The sidebar can only show text, so {@code font/guide_icons.json}
     * maps one unused character per objective to a texture, such as the Code Block's.
     */
    public static final Identifier ICON_FONT = Identifier.of(PyCraft.MOD_ID, "guide_icons");
    /** The first of the icon characters; objective n (from 0) has ICON_FIRST + n. The closing lines have none. */
    public static final char ICON_FIRST = '\uE000';

    /** How often the guide checks whether its objective is done: every half second. */
    public static final int CHECK_EVERY_TICKS = 10;

    private GuideScoreboard() {
    }

    /** Which objective the world is on, counting from 0. */
    public static int step(MinecraftServer server) {
        ServerScoreboard scoreboard = server.getScoreboard();
        ScoreboardObjective progress = scoreboard.getNullableObjective(PROGRESS_OBJECTIVE);
        if (progress == null) {
            return 0;
        }
        var score = scoreboard.getScore(ScoreHolder.fromName(PROGRESS_HOLDER), progress);
        int step = score == null ? 0 : score.getScore();
        return Math.max(0, Math.min(step, OBJECTIVES.size() - 1));
    }

    /** Moves the guide to an objective, counting from 0, and shows it. */
    public static void setStep(MinecraftServer server, int step) {
        ServerScoreboard scoreboard = server.getScoreboard();
        ScoreboardObjective progress = scoreboard.getNullableObjective(PROGRESS_OBJECTIVE);
        if (progress == null) {
            progress = scoreboard.addObjective(PROGRESS_OBJECTIVE, ScoreboardCriterion.DUMMY,
                    Text.literal(PROGRESS_OBJECTIVE), ScoreboardCriterion.RenderType.INTEGER, false, null);
        }
        scoreboard.getOrCreateScore(ScoreHolder.fromName(PROGRESS_HOLDER), progress).setScore(step);
        show(server);
    }

    /** Called every tick: about twice a second, checks whether the current objective is done, and moves on. */
    public static void tick(MinecraftServer server) {
        if (server.getTicks() % CHECK_EVERY_TICKS != 0) {
            return;
        }
        int step = step(server);
        if (server.getPlayerManager().getPlayerList().stream().anyMatch(player -> hasDone(player, step))) {
            setStep(server, step + 1);
        }
    }

    /**
     * Whether the player has done this objective: the Code Block in their inventory, then the same as the
     * Hello, World! advancement, then the same as Midas' Touch, then the same as Shapeshifter, then the same as Construction, then the same as
     * Picture Perfect, then every one of the mod's advancements. An advancement earned before the guide reached its
     * objective counts too. The closing lines are never done.
     */
    static boolean hasDone(ServerPlayerEntity player, int step) {
        return switch (step) {
            case 0 -> hasCodeBlock(player);
            case 1 -> PyCraftAdvancements.has(player, PyCraftAdvancements.FIRST_SCRIPT);
            case 2 -> PyCraftAdvancements.has(player, PyCraftAdvancements.GOLD_TRAIL);
            case 3 -> PyCraftAdvancements.has(player, PyCraftAdvancements.SHAPESHIFTER);
            case 4 -> PyCraftAdvancements.has(player, PyCraftAdvancements.CONSTRUCTION);
            case 5 -> PyCraftAdvancements.has(player, PyCraftAdvancements.IMAGE_TRANSFORM);
            case 6 -> PyCraftAdvancements.hasEvery(player);
            default -> false;
        };
    }

    /** The first objective is done once the plain Code Block (not a demo block) is in the player's inventory. */
    public static boolean hasCodeBlock(PlayerEntity player) {
        return player.getInventory().contains(stack -> stack.isOf(PyCraft.CODE_BLOCK.asItem()));
    }

    /** The icon of objective {@code step}, counting from 0, as one character of the icon font. */
    public static Text icon(int step) {
        // white, because a colour would tint the picture
        return Text.literal(String.valueOf((char) (ICON_FIRST + step)))
                .styled(style -> style.withFont(ICON_FONT).withColor(Formatting.WHITE));
    }

    /** Shows the guide in the sidebar, creating it the first time and replacing any lines it had before. */
    public static void show(MinecraftServer server) {
        ServerScoreboard scoreboard = server.getScoreboard();
        ScoreboardObjective guide = scoreboard.getNullableObjective(OBJECTIVE);
        if (guide == null) {
            guide = scoreboard.addObjective(OBJECTIVE, ScoreboardCriterion.DUMMY,
                    Text.translatable(TITLE_KEY).formatted(Formatting.YELLOW, Formatting.BOLD),
                    ScoreboardCriterion.RenderType.INTEGER, true, BlankNumberFormat.INSTANCE);
        }
        scoreboard.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, guide);
        // clear the old lines first, so a line that is no longer part of the guide does not stay behind
        for (ScoreboardEntry entry : List.copyOf(scoreboard.getScoreboardEntries(guide))) {
            scoreboard.removeScore(ScoreHolder.fromName(entry.owner()), guide);
        }

        // the sidebar sorts lines by score, highest first, so the top line gets the highest score
        // a holder name starting with # is never drawn in the sidebar, so these names must not start with one
        List<Text> lines = new ArrayList<>();
        lines.add(Text.empty());
        lines.add(Text.translatable(HEADING_KEY).formatted(Formatting.WHITE));
        lines.add(Text.empty());       // a two-line gap, so the heading and the objective do not look cramped
        lines.add(Text.empty());
        int step = step(server);
        List<String> keys = OBJECTIVES.get(step);
        for (int line = 0; line < keys.size(); line++) {
            Text words = Text.translatable(keys.get(line)).formatted(Formatting.YELLOW);
            boolean hasIcon = line == 0 && step < OBJECTIVES.size() - 1;
            lines.add(hasIcon ? Text.empty().append(icon(step)).append(" ").append(words) : words);
        }
        for (int line = 0; line < lines.size(); line++) {
            var score = scoreboard.getOrCreateScore(ScoreHolder.fromName("pycraft_guide_" + line), guide);
            score.setScore(lines.size() - line);
            score.setDisplayText(lines.get(line));
        }
    }
}
