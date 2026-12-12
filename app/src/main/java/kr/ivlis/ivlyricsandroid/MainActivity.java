package kr.ivlis.ivlyricsandroid;

/** Retains the standalone app's launcher component while sharing its lyrics implementation. */
public final class MainActivity extends BaseLyricsActivity {
    @Override
    protected void onResume() {
        super.onResume();
        NowPlayingService.ensureNotificationListenerConnected(this);
    }
}
