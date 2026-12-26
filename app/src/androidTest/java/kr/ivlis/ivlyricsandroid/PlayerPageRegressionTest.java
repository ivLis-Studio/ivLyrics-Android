package kr.ivlis.ivlyricsandroid;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import org.junit.Test;
import static org.junit.Assert.*;

/** The player page while a finger rests on its progress bar, and its pictures while the song changes. */
@android.annotation.TargetApi(30)
public final class PlayerPageRegressionTest extends UiDriver {
    @Test public void theTimesStayWithTheFinger() {
        launch("en");
        onMain(() -> {
            activity.view("settingsPanel").setVisibility(View.GONE);
            activity.call("isolateCoveredPages");
        });
        View bar = activity.view("playerProgressView");
        TextView elapsed = (TextView) activity.view("elapsedView");
        playbackFrame();
        assertEquals("0:12", elapsed.getText().toString());
        float[] middle = target(bar, 16);
        touch(MotionEvent.ACTION_DOWN, middle[0], middle[1]);
        String finger = elapsed.getText().toString();
        assertEquals("the middle of two minutes", "1:00", finger);
        for (int frame = 0; frame < 3; frame++) {
            playbackFrame();
            assertEquals("the playback goes on under a resting finger", finger, elapsed.getText().toString());
        }
        touch(MotionEvent.ACTION_CANCEL, middle[0], middle[1]);
        playbackFrame();
        assertEquals("a drag the system takes over puts the time back", "0:12", elapsed.getText().toString());
    }

    /** The next frame of the playback clock, which this fixture does not run, with the times due again. */
    private void playbackFrame() {
        onMain(() -> {
            activity.put("lastProgressUiUpdateMs", 0L);
            activity.call("updatePlaybackUi", new Class<?>[]{long.class}, System.nanoTime());
        });
    }

    @Test public void aCoverStaysUntilTheNextOneIsThere() {
        launch("en");
        animations(true);
        ImageView view = add(new ImageView(activity));
        Bitmap red = plain(Color.RED), blue = plain(Color.BLUE);
        onMain(() -> CoverDrawable.show(view, red, true));
        await("the first cover is there", () -> middle(view) == Color.RED);
        onMain(() -> {
            // The title of the next song is there, then its cover.
            CoverDrawable.show(view, null, true);
            assertEquals("the old cover waits", Color.RED, middle(view));
            CoverDrawable.show(view, blue, true);
            assertEquals("and the new one begins on it", Color.RED, middle(view));
        });
        await("the new cover is there", () -> {
            int shown = middle(view);
            assertEquals("nothing shows through both", 255, Color.alpha(shown));
            return shown == Color.BLUE;
        });
        onMain(() -> {
            // A song of the same album.
            CoverDrawable.show(view, null, true);
            CoverDrawable.show(view, blue, true);
            assertEquals("the same cover stays", Color.BLUE, middle(view));
            CoverDrawable.show(view, null, true);
        });
        await("a song without a cover leaves the place empty", () -> middle(view) == Color.TRANSPARENT);
    }

    @Test public void theBackgroundWaitsForThePictureAndFollowsTheSongsOwnSettings() {
        launch("en");
        animations(true);
        PlayerBackgroundView view = add(new PlayerBackgroundView(activity));
        Bitmap red = plain(Color.RED), blue = plain(Color.BLUE);
        onMain(() -> {
            view.setBackgroundSettings(background(AiLyricsSettings.BACKGROUND_MODE_GRADIENT, false));
            view.setArtwork(red, "a");
        });
        await("the first picture is there", () -> ready(view, red));
        onMain(() -> {
            view.setArtwork(null, "b|missing");
            view.setArtwork(null, "b|missing");
            assertSame("the last picture waits", red, read(view, "sourceArtwork"));
            view.setArtwork(blue, "b");
            assertNotNull("and fades into the next one", read(view, "outgoingArtwork"));
        });
        await("the next picture is there alone", () -> ready(view, blue) && read(view, "outgoingArtwork") == null);
        for (AiLyricsSettings.BackgroundSettings own : new AiLyricsSettings.BackgroundSettings[]{
                background(AiLyricsSettings.BACKGROUND_MODE_GRADIENT, true),
                background(AiLyricsSettings.BACKGROUND_MODE_BLUR_GRADIENT, false)}) {
            onMain(() -> {
                view.setBackgroundSettings(background(AiLyricsSettings.BACKGROUND_MODE_GRADIENT, false));
                view.setArtwork(red, "a");
                assertNotNull("a fade is prepared", read(view, "outgoingArtwork"));
                view.setBackgroundSettings(own);
                assertNull("a background that is not drawn often enough drops it", read(view, "outgoingArtwork"));
                view.setArtwork(blue, "b");
            });
            await("the picture is ready", () -> ready(view, blue));
        }
        onMain(() -> view.setArtwork(null, "c|missing"));
        await("a song without a picture leaves none", () -> read(view, "sourceArtwork") == null);
        onMain(() -> {
            view.setArtwork(red, "a");
            view.setArtwork(null, "");
            assertNull("no song needs no picture", read(view, "sourceArtwork"));
        });

        // The picture comes after all, while the last one is leaving.
        onMain(() -> {
            view.setBackgroundSettings(background(AiLyricsSettings.BACKGROUND_MODE_GRADIENT, false));
            view.setArtwork(red, "a");
        });
        await("the picture is ready", () -> ready(view, red));
        onMain(() -> {
            view.setArtwork(null, "d|missing");
            call(view, "dropArtwork");
            assertNotNull("the last picture fades out", read(view, "outgoingArtwork"));
            view.setArtwork(blue, "d");
            assertNotNull("and goes on fading over the late one", read(view, "outgoingArtwork"));
        });
        await("the late picture is there alone", () -> ready(view, blue) && read(view, "outgoingArtwork") == null);
    }

    /** The picture is the song's own, and what is drawn was made from it. */
    private static boolean ready(PlayerBackgroundView view, Bitmap artwork) {
        Bitmap blurred = (Bitmap) read(view, "blurredArtwork");
        if (read(view, "sourceArtwork") != artwork || blurred == null) return false;
        middle(view);
        return blurred.getPixel(blurred.getWidth() / 2, blurred.getHeight() / 2) == artwork.getPixel(0, 0);
    }

    private static AiLyricsSettings.BackgroundSettings background(String mode, boolean still) {
        return new AiLyricsSettings.BackgroundSettings(mode, 30, 20, false, still, "#1e3a8a", 100);
    }

    private <T extends View> T add(T view) {
        onMain(() -> activity.addContentView(view, new FrameLayout.LayoutParams(dp(120), dp(120))));
        await("the view is there", () -> view.isShown() && view.isLaidOut());
        return view;
    }

    private static Bitmap plain(int color) {
        Bitmap bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        return bitmap;
    }

    private static void call(Object owner, String method) {
        try {
            java.lang.reflect.Method found = owner.getClass().getDeclaredMethod(method);
            found.setAccessible(true);
            found.invoke(owner);
        } catch (ReflectiveOperationException error) { throw new AssertionError(method, error); }
    }

    private static int middle(View view) {
        Bitmap bitmap = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(bitmap));
        int color = bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() / 2);
        bitmap.recycle();
        return color;
    }
}
