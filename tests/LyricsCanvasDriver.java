package kr.ivlis.ivlyricsandroid;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;

import java.io.PrintWriter;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;

/**
 * Plays songs through the complete production LyricsView, and long titles through SlidingTextView,
 * frame by frame, on recording Android stubs. The runner compiles this file against two versions of
 * the views and compares what each display frame shows: the hash of every canvas call, argument and
 * paint of the last drawn frame.
 */
public final class LyricsCanvasDriver {
    private static final long FRAME_NANOS = 16_666_667L;
    private static final com.sun.management.ThreadMXBean THREADS =
            (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();

    private static List<LyricsLine.Syllable> syllables(String text, long start, long end, int codePointsEach) {
        List<LyricsLine.Syllable> result = new ArrayList<>();
        int[] points = text.codePoints().toArray();
        int count = (points.length + codePointsEach - 1) / codePointsEach;
        for (int index = 0; index < count; index++) {
            int from = index * codePointsEach, to = Math.min(points.length, from + codePointsEach);
            result.add(new LyricsLine.Syllable(new String(points, from, to - from),
                    start + (end - start) * index / count, start + (end - start) * (index + 1) / count));
        }
        return result;
    }

    private static List<LyricsLine.Syllable> styled(String text, long start, long end) {
        List<LyricsLine.Syllable> result = new ArrayList<>();
        String[] kinds = {"wave", "pulse", "glow", "echo", "sway", "glitch"};
        List<LyricsLine.Syllable> plain = syllables(text, start, end, 2);
        for (int index = 0; index < plain.size(); index++) {
            LyricsLine.Syllable syllable = plain.get(index);
            boolean inline = index % 3 == 1;
            result.add(new LyricsLine.Syllable(syllable.text, syllable.startTimeMs, syllable.endTimeMs, false,
                    inline, inline ? kinds[index % kinds.length] : "", inline ? "FEMALE 2" : "", "", ""));
        }
        return result;
    }

    private static final String[] TEXTS = {
            "별이 쏟아지는 밤에 우리 함께 걸어가요", "漢字と仮名の歌", "Dancing in the moonlight, never let me go tonight",
            "مرحبا بالعالم الجميل", "사랑해 you always 영원히 with me 언제까지나 이 자리에서", "ネオンが光る街で君を探してる"};
    private static final String[] SPEAKERS = {"", "MALE 1", "FEMALE 2", "CUSTOM", "speaker-b", "duet 1"};
    private static final String[] KINDS = {"vocal", "vocal", "wave", "sparkle", "adlib", "vocal"};

    /** Karaoke lines with every script, kind, speaker, part count, supplement and interlude the view draws. */
    static LyricsResult karaoke(boolean supplements) {
        List<LyricsLine> lines = new ArrayList<>();
        long start = 6_000L;
        for (int index = 0; index < 26; index++) {
            String text = TEXTS[index % TEXTS.length] + (index % 5 == 4 ? " " + index : "");
            long end = start + 1_500L + index % 4 * 420L;
            String ruby = index % 6 == 1 ? "<ruby>漢字<rt>かんじ</rt></ruby>と<ruby>仮名<rt>かな</rt></ruby>の<ruby>歌<rt>うた</rt></ruby>" : "";
            List<LyricsLine.Syllable> timed = index % 7 == 3 ? styled(text, start, end) : syllables(text, start, end, 1 + index % 3);
            List<LyricsLine.VocalPart> parts = new ArrayList<>();
            int partCount = index % 9 == 4 ? 2 : index % 9 == 8 ? 5 : index % 6 == 5 ? 1 : 0;
            for (int part = 0; part < partCount; part++) {
                String partText = part == 0 ? text : TEXTS[(index + part) % TEXTS.length];
                long partStart = start + part * 260L;
                parts.add(new LyricsLine.VocalPart("p" + part, part == 0 ? "lead" : "background", SPEAKERS[(index + part) % SPEAKERS.length],
                        "#7fd1ff", "FEMALE 1", KINDS[(index + part) % KINDS.length], partText,
                        syllables(partText, partStart, end + part * 180L, 2),
                        supplements && part != 1 ? "bareum " + part + " " + index : "", supplements ? "translated " + partText : "", ""));
            }
            lines.add(new LyricsLine(start, end, text, timed, SPEAKERS[index % SPEAKERS.length], "#f0aabb", "MALE 1",
                    KINDS[index % KINDS.length], parts, supplements ? (index % 5 == 2 ? text : "byeori ssodajineun bame " + index) : "",
                    supplements ? "A translation of line " + index + " that is long enough to wrap onto a second row" : "", ruby));
            start = index % 4 == 1 ? end - 500L : end + 140L;
            if (index == 7) {
                lines.add(new LyricsLine(end + 100L, end + 3_100L, "♪", Collections.emptyList()));
                start = end + 3_100L;
            } else if (index == 11) {
                lines.add(new LyricsLine(end + 100L, end + 2_100L, "(&#9834; Instrumental &sung;)".replace("Instrumental ", ""), Collections.emptyList()));
                start = end + 2_600L;
            } else if (index == 14) {
                start = end + 7_000L;
            }
        }
        return new LyricsResult(lines, "Fixture", "", true);
    }

    static LyricsResult lineSynced(int count) {
        List<LyricsLine> lines = new ArrayList<>();
        long start = 400L;
        for (int index = 0; index < count; index++) {
            boolean marker = index % 13 == 12;
            long end = start + 900L + index % 3 * 600L;
            lines.add(new LyricsLine(start, end, marker ? "♪" : TEXTS[index % TEXTS.length], Collections.emptyList(), "", "", "", "vocal",
                    Collections.emptyList(), marker || index % 2 == 0 ? "" : "reading " + index, marker ? "" : "meaning of " + index, ""));
            start = index % 10 == 9 ? end + 5_200L : end + 20L;
        }
        return new LyricsResult(lines, "Fixture", "", false);
    }

    private static LyricsResult untimed() {
        List<LyricsLine> lines = new ArrayList<>();
        for (int index = 0; index < 12; index++) lines.add(new LyricsLine(0L, 0L, TEXTS[index % TEXTS.length], Collections.emptyList()));
        return new LyricsResult(lines, "Fixture", "", false);
    }

    private static List<CulturalAnnotation> annotations() {
        return List.of(new CulturalAnnotation(0, "별이", "A star. More."), new CulturalAnnotation(1, "漢字", "Letters from China"),
                new CulturalAnnotation(8, "moonlight", "Moon and light"), new CulturalAnnotation(4, "영원히", "Forever"),
                new CulturalAnnotation(17, "君", "You"), new CulturalAnnotation(22, "우리", "We"), new CulturalAnnotation(24, "사랑해", "I love you"));
    }

    private interface Setup { void apply(LyricsView view); }
    /** Changes the view or the playback before a frame; returns the position to play on from. */
    private interface Script { double before(LyricsView view, int frame, double position); }

    private final PrintWriter log;
    private final MessageDigest digest = MessageDigest.getInstance("SHA-256");
    private final String dump = System.getProperty("dump", "");

    private LyricsCanvasDriver(PrintWriter log) throws Exception { this.log = log; }

    private static LyricsView view(Setup setup) {
        SystemClock.now = 100_000L;
        ValueAnimator.enabled = true;
        LyricsView view = new LyricsView(new Context());
        view.attach();
        setup.apply(view);
        view.size(1040, 1720);
        return view;
    }

    private void play(String name, int frames, double from, Setup setup, Script script) throws Exception {
        LyricsView view = view(setup);
        Canvas canvas = new Canvas();
        long nanos = SystemClock.now * 1_000_000L;
        double position = from;
        String shown = "";
        for (int frame = 0; frame < frames; frame++) {
            nanos += FRAME_NANOS;
            // The display frame starts at its vsync; this view draws a little later in it.
            SystemClock.now = nanos / 1_000_000L + 2L;
            view.runQueue();
            double next = script.before(view, frame, position);
            boolean playing = next >= 0d;
            position = playing ? next : -next - 1d;
            view.setPlaybackFrame(position, nanos);
            canvas.target = new StringBuilder(16_384);
            if (view.frame(canvas, nanos / 1_000_000L)) shown = canvas.target.toString();
            String hash = HexFormat.of().formatHex(digest.digest(shown.getBytes(StandardCharsets.UTF_8)), 0, 8);
            log.println(name + ' ' + frame + ' ' + Math.round(position) + ' ' + hash);
            if (dump.equals(name + ':' + frame)) System.out.println(shown);
            if (playing) position += FRAME_NANOS / 1_000_000d;
        }
        System.out.println("draws " + name + ' ' + view.draws + ' ' + frames);
    }

    /** A title too long for its room slides to its end and back; the page changes around it. */
    private void playTitle(String name, int frames, long frameNanos, String title, boolean eventful) throws Exception {
        SystemClock.now = 100_000L;
        ValueAnimator.enabled = true;
        SlidingTextView view = new SlidingTextView(new Context());
        view.setEdgeFadeEnabled(false);
        view.attach();
        view.setText(title);
        view.getPaint().setTextSize(77f);
        view.size(932, 104);
        Canvas canvas = new Canvas();
        long nanos = SystemClock.now * 1_000_000L;
        String shown = "";
        for (int frame = 0; frame < frames; frame++) {
            nanos += frameNanos;
            SystemClock.now = nanos / 1_000_000L + 2L;
            if (eventful) {
                if (frame == 300) view.setText(title + " (Remastered)");
                if (frame == 340) view.setTextColor(0xDCFFFFFF);
                if (frame == 700) view.size(760, 104);
                if (frame == 900) view.setEdgeFadeEnabled(true);
                if (frame == 1100) view.setEdgeFadeEnabled(false);
                if (frame == 1400) { ValueAnimator.enabled = false; view.invalidate(); }
                if (frame == 1500) { ValueAnimator.enabled = true; view.invalidate(); }
                if (frame == 1800) view.setText("Short");
                if (frame == 1900) view.setText(title);
            }
            view.runQueue();
            canvas.target = new StringBuilder(1024);
            if (view.frame(canvas, nanos / 1_000_000L)) shown = canvas.target.toString();
            log.println(name + ' ' + frame + ' ' + SystemClock.now + ' '
                    + HexFormat.of().formatHex(digest.digest(shown.getBytes(StandardCharsets.UTF_8)), 0, 8));
        }
        System.out.println("draws " + name + ' ' + view.draws + ' ' + frames);
    }

    /**
     * Where titles stand in both layout directions: against the side the page begins at, or, too long
     * for the page, at their own beginning, from which they slide. Returns how many stand wrong.
     */
    private static int misplacedTitles() {
        String latin = "Someone With A Long Name (Original Television Soundtrack) [Remastered]";
        String arabic = "أغنية طويلة جدا لا يتسع لها عرض الصفحة في التطبيق أبدا (نسخة جديدة)";
        int misplaced = 0;
        for (boolean rtl : new boolean[]{false, true}) {
            for (String title : new String[]{"Short", "قصير", latin, arabic}) {
                for (boolean animated : new boolean[]{true, false}) {
                    SystemClock.now = 100_000L;
                    ValueAnimator.enabled = animated;
                    SlidingTextView view = new SlidingTextView(new Context());
                    view.setEdgeFadeEnabled(false);
                    view.attach();
                    view.setLayoutDirection(rtl ? android.view.View.LAYOUT_DIRECTION_RTL : android.view.View.LAYOUT_DIRECTION_LTR);
                    view.setText(title);
                    view.getPaint().setTextSize(77f);
                    view.size(932, 104);
                    float right = 932f - view.getPaint().measureText(title);
                    if ((right < 0f) != (title.length() > 10)) throw new AssertionError(title + " is not of the length meant");
                    Canvas canvas = new Canvas();
                    view.frame(canvas, SystemClock.now);
                    boolean wrong = canvas.textX != ((right < 0f ? title == arabic : rtl) ? right : 0f);
                    if (right < 0f && animated) {
                        // It rests, slides for at most 5.6 seconds and rests at its end.
                        SystemClock.now += 7_000L;
                        view.invalidate();
                        view.frame(canvas, SystemClock.now);
                        wrong |= canvas.textX != (title == arabic ? 0f : right);
                    }
                    if (wrong) misplaced++;
                }
            }
        }
        return misplaced;
    }

    private static double paused(double position) { return -position - 1d; }

    /** Seeks both ways, pauses, a manual scroll with a fling, a drag another window cancels, a page resize and a cover. */
    private static double eventful(LyricsView view, int frame, double position) {
        if (frame == 420) return position + 9_000d;
        if (frame == 640) return position - 12_000d;
        if (frame == 900) view.size(1040, 1500);
        if (frame == 930) view.size(900, 1500);
        if (frame == 1000) view.resumeAfterCover();
        int gesture = frame - 1100;
        if (gesture == 0) view.onTouchEvent(new MotionEvent(MotionEvent.ACTION_DOWN, 900f));
        if (gesture > 0 && gesture < 14) view.onTouchEvent(new MotionEvent(MotionEvent.ACTION_MOVE, 900f - gesture * 38f));
        if (gesture == 14) view.onTouchEvent(new MotionEvent(MotionEvent.ACTION_UP, 900f - 14 * 38f));
        if (frame >= 740 && frame < 800) return paused(position);
        return position;
    }

    private void compare() throws Exception {
        Setup karaoke = view -> {
            view.setUiText("Loading", "None", "Prelude", "Break", "Postlude");
            view.setJapaneseFuriganaEnabled(true);
            view.setTrackDuration(140_000L);
            view.setResult(karaoke(true));
        };
        play("character", 1500, 0d, karaoke, LyricsCanvasDriver::eventful);
        play("character-late", 2100, 30_000d, karaoke, (view, frame, position) -> position);
        play("word-center", 1500, 5_000d, view -> {
            karaoke.apply(view);
            view.setKaraokeDisplayGranularity(AiLyricsSettings.KARAOKE_DISPLAY_WORD);
            view.setLyricTextAlignment(AiLyricsSettings.LYRICS_ALIGN_CENTER);
            view.setSpeakerColorSettings(AiLyricsSettings.SpeakerColorSettings.defaults());
        }, LyricsCanvasDriver::eventful);
        play("line-right", 1200, 14_000d, view -> {
            karaoke.apply(view);
            view.setKaraokeDisplayGranularity(AiLyricsSettings.KARAOKE_DISPLAY_LINE);
            view.setLyricTextAlignment(AiLyricsSettings.LYRICS_ALIGN_RIGHT);
            view.setUseCreatorSpeakerColors(false);
        }, LyricsCanvasDriver::eventful);
        play("expressive-lead", 1500, 5_500d, view -> {
            karaoke.apply(view);
            view.setKaraokeExpressiveMotion(true);
            view.setSyncedLyricsKaraokeAnimationEnabled(true);
            view.setTypographySizeMultiplier(0.78f);
            view.setSidePaddingSp(9f);
        }, LyricsCanvasDriver::eventful);
        // Supplements load, stream in and finish while the song plays; settings change under it.
        play("streaming", 1500, 5_000d, view -> {
            view.setResult(karaoke(false));
            view.setSupplementLoading(true, true, AiLyricsRepository.TranslationRows.ALL);
        }, (view, frame, position) -> {
            if (frame == 200) view.setResult(partly(9));
            if (frame == 320) view.setResult(partly(26));
            if (frame == 340) view.setSupplementLoading(false, false, AiLyricsRepository.TranslationRows.ALL);
            if (frame == 500) view.setKaraokeBounceEffectEnabled(false);
            if (frame == 620) view.setInterludeLabelsEnabled(false);
            if (frame == 700) view.setOriginalVisible(false);
            if (frame == 800) view.setOriginalVisible(true);
            if (frame == 860) view.setAutoInstrumentalBreakEnabled(false);
            if (frame == 940) view.setTypographySettings(AiLyricsSettings.TypographySettings.defaults());
            if (frame == 1000) view.setResult(karaoke(true));
            if (frame == 1200) view.setResult(lineSynced(30));
            return frame == 1200 ? 0d : position;
        });
        play("pronunciation-fill", 1500, 5_000d, LyricsCanvasDriver::fillPronunciation, (view, frame, position) -> position);
        play("line-synced", 2400, 0d, view -> {
            view.setTrackDuration(120_000L);
            view.setResult(lineSynced(48));
        }, LyricsCanvasDriver::eventful);
        play("line-synced-animated", 1500, 0d, view -> {
            view.setTrackDuration(120_000L);
            view.setSyncedLyricsKaraokeAnimationEnabled(true);
            view.setResult(lineSynced(48));
        }, LyricsCanvasDriver::eventful);
        play("reduced-motion", 1500, 5_000d, view -> { karaoke.apply(view); ValueAnimator.enabled = false; }, LyricsCanvasDriver::eventful);
        play("untimed", 200, 0d, view -> view.setResult(untimed()), (view, frame, position) -> position);
        play("loading", 200, 0d, view -> view.setResult(LyricsResult.loading("Loading lyrics")), (view, frame, position) -> {
            if (frame == 120) view.setResult(LyricsResult.empty("No lyrics for this song"));
            return position;
        });
        String title = "사랑해 영원히 (feat. Someone With A Long Name) [Original Television Soundtrack]";
        playTitle("title", 3600, FRAME_NANOS, title, true);
        playTitle("title-120hz", 2400, 8_333_333L, title + title, false);
        playTitle("title-short", 120, FRAME_NANOS, "별", false);
        // The frozen view loses markers of rows it wraps ahead (see annotationMarkers), so these arrive after that.
        play("annotated", 1500, 5_000d, karaoke, (view, frame, position) -> {
            if (frame == 40) view.setCulturalAnnotations(annotations(), AiLyricsSettings.CULTURAL_FONT_PRETENDARD, 14, 300, 60);
            return frame == 600 ? position + 20_000d : position;
        });
    }

    /** Notes under a line whose lyric does not show their marker, after the page changed its width. */
    private static int annotationMarkers() {
        List<LyricsLine> lines = new ArrayList<>();
        List<CulturalAnnotation> notes = new ArrayList<>();
        for (int index = 0; index < 24; index++) {
            String text = "word" + index + " in a line";
            List<LyricsLine.VocalPart> parts = index % 4 != 3 ? Collections.emptyList()
                    : List.of(new LyricsLine.VocalPart("lead", "lead", "", "vocal", text, syllables(text, index * 2_000L, index * 2_000L + 1_800L, 3)));
            lines.add(new LyricsLine(index * 2_000L, index * 2_000L + 1_800L, text,
                    index % 2 == 0 ? Collections.emptyList() : syllables(text, index * 2_000L, index * 2_000L + 1_800L, 2), "", "vocal", parts));
            notes.add(new CulturalAnnotation(index, "word" + index, "Note " + index));
        }
        LyricsView view = view(created -> {
            created.setResult(new LyricsResult(lines, "Fixture", "", false));
            created.setCulturalAnnotations(notes, AiLyricsSettings.CULTURAL_FONT_PRETENDARD, 14, 300, 60);
        });
        Canvas canvas = new Canvas();
        long nanos = SystemClock.now * 1_000_000L;
        int lost = 0;
        String shown = "";
        for (int frame = 0; frame < 24 * 120; frame++) {
            nanos += FRAME_NANOS;
            SystemClock.now = nanos / 1_000_000L + 2L;
            view.runQueue();
            if (frame == 60) view.size(980, 1720);
            view.setPlaybackFrame(frame * FRAME_NANOS / 1_000_000d, nanos);
            canvas.target = new StringBuilder();
            if (view.frame(canvas, nanos / 1_000_000L)) shown = canvas.target.toString();
            if (frame % 120 != 100) continue;
            int line = frame / 120;
            StringBuilder texts = new StringBuilder();
            String last = "";
            for (String operation : shown.split("\n")) {
                if (!operation.startsWith("text \"")) continue;
                String text = operation.substring(6, operation.indexOf('"', 6));
                // A sung piece is drawn twice, the filled one over the unsung one.
                if (!text.equals(last)) texts.append(text);
                last = text;
            }
            // Rows are drawn from the top: this line's lyric stands between the note above it and its own.
            int note = texts.lastIndexOf("1. Note " + line);
            if (note < 0) throw new AssertionError("note " + line + " is not shown");
            if (!texts.substring(Math.max(0, texts.lastIndexOf("1. Note ", note - 1)), note).contains("[1]")) lost++;
        }
        return lost;
    }

    /**
     * Paused with animations off, where no frame comes by itself: a fling, a drag another window
     * cancels, and a drag that ends at rest. Returns how many of them leave the page away from the
     * line the song is at ten seconds later.
     */
    private static int strandedScrolls() {
        int stranded = 0;
        for (int gesture = 0; gesture < 3; gesture++) {
            LyricsView view = view(target -> target.setResult(karaoke(true)));
            ValueAnimator.enabled = false;
            Canvas canvas = new Canvas();
            long nanos = SystemClock.now * 1_000_000L;
            String before = "", shown = "";
            for (int frame = 0; frame < 700; frame++) {
                nanos += FRAME_NANOS;
                SystemClock.now = nanos / 1_000_000L + 2L;
                view.runQueue();
                view.setPlaybackFrame(30_000d, nanos);
                if (frame == 50) {
                    before = shown;
                    view.onTouchEvent(new MotionEvent(MotionEvent.ACTION_DOWN, 900f));
                }
                if (frame > 50 && frame < 60) view.onTouchEvent(new MotionEvent(MotionEvent.ACTION_MOVE, 900f - (frame - 50) * 60f));
                if (frame == (gesture == 2 ? 90 : 60)) {
                    view.onTouchEvent(new MotionEvent(gesture == 1 ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP, 360f));
                }
                canvas.target = new StringBuilder(16_384);
                if (view.frame(canvas, nanos / 1_000_000L)) shown = canvas.target.toString();
                if (frame == 100 && shown.equals(before)) throw new AssertionError("gesture " + gesture + " did not scroll");
            }
            if (!shown.equals(before)) stranded++;
        }
        return stranded;
    }

    private static LyricsResult partly(int supplemented) {
        LyricsResult plain = karaoke(false), full = karaoke(true);
        List<LyricsLine> lines = new ArrayList<>(plain.lines);
        for (int index = 0; index < Math.min(supplemented, lines.size()); index++) lines.set(index, full.lines.get(index));
        return new LyricsResult(lines, "Fixture", "", true);
    }

    private static void fillPronunciation(LyricsView view) {
        LyricsResult song = karaoke(true);
        view.setJapaneseFuriganaEnabled(true);
        view.setTrackDuration(140_000L);
        view.setResult(song);
        // The fill belongs to the lines of this very result.
        view.setPronunciationFill(PronunciationFirst.fill(song, Collections.emptyMap()));
    }

    /** Bytes and time per frame inside the view, with a canvas that only counts. */
    private static void measure(String name, double from, double until, Setup setup) {
        for (int round = 0; round < 6; round++) {
            LyricsView view = view(setup);
            Canvas canvas = new Canvas();
            long nanos = SystemClock.now * 1_000_000L;
            double position = Math.max(0d, from - 3_000d);
            long bytes = 0L, time = 0L, measures = 0L, shaders = 0L, largest = 0L;
            int frames = 0;
            while (position < until) {
                nanos += FRAME_NANOS;
                SystemClock.now = nanos / 1_000_000L + 2L;
                view.runQueue();
                boolean counted = position >= from;
                long beforeBytes = THREADS.getCurrentThreadAllocatedBytes(), beforeTime = System.nanoTime();
                long beforeMeasures = Paint.measures, beforeShaders = Shader.created;
                view.setPlaybackFrame(position, nanos);
                view.frame(canvas, nanos / 1_000_000L);
                long frameTime = System.nanoTime() - beforeTime;
                if (counted) {
                    time += frameTime;
                    long frameBytes = THREADS.getCurrentThreadAllocatedBytes() - beforeBytes;
                    largest = Math.max(largest, frameBytes);
                    bytes += frameBytes;
                    measures += Paint.measures - beforeMeasures;
                    shaders += Shader.created - beforeShaders;
                    frames++;
                }
                position += FRAME_NANOS / 1_000_000d;
            }
            if (round == 5) {
                System.out.printf(java.util.Locale.ROOT, "measure %s frames=%d bytes=%d largest=%d us=%.1f measures=%.3f shaders=%.3f%n",
                        name, frames, bytes / frames, largest, time / 1000d / frames, measures / (double) frames, shaders / (double) frames);
            }
        }
    }

    public static void main(String[] arguments) throws Exception {
        if (arguments[0].equals("markers")) {
            System.out.println(annotationMarkers());
            return;
        }
        if (arguments[0].equals("titles")) {
            System.out.println(misplacedTitles());
            return;
        }
        if (arguments[0].equals("scrolls")) {
            System.out.println(strandedScrolls());
            return;
        }
        if (arguments[0].equals("measure")) {
            Setup karaoke = view -> {
                view.setJapaneseFuriganaEnabled(true);
                view.setTrackDuration(140_000L);
                view.setResult(karaoke(true));
            };
            measure("karaoke", 6_000d, 40_000d, karaoke);
            measure("pronunciation-fill", 6_000d, 40_000d, LyricsCanvasDriver::fillPronunciation);
            measure("line-synced", 1_000d, 60_000d, view -> { view.setTrackDuration(120_000L); view.setResult(lineSynced(48)); });
            return;
        }
        try (PrintWriter log = new PrintWriter(Files.newBufferedWriter(Path.of(arguments[0])))) {
            new LyricsCanvasDriver(log).compare();
        }
    }
}
