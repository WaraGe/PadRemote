// SPDX-License-Identifier: GPL-3.0-only
// PadRemote — v0.1.19 home-screen media widget provider (Android glue over HomeWidget rules).
package dev.warage.padremote;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/**
 * v0.1.19 home-screen media widget: prev · play/pause · next for ONE explicitly chosen saved PC.
 *
 * <p>Rules live in the pure-Java {@link HomeWidget} (JVM-tested): only the three media commands,
 * no queue or retry (a failed tap is one attempt and the key is never resent after the connection
 * returns), no fallback to another PC when the target is removed or its token is cleared, and a
 * "연결 확인 필요" status when the PC does not answer. The provider only adds the Android glue:
 * RemoteViews rendering, PendingIntent broadcasts and one background request per tap
 * ({@link RemoteClient} — the same {@code /api/media} request the in-app buttons send).
 */
public final class MediaWidgetProvider extends AppWidgetProvider {
  private static final int REQ_PREV = 1;
  private static final int REQ_PLAY = 2;
  private static final int REQ_NEXT = 3;
  private static final int REQ_OPEN = 4;

  @Override
  public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
    if (appWidgetIds == null) return;
    for (int id : appWidgetIds) render(context, manager, id);
  }

  @Override
  public void onReceive(Context context, Intent intent) {
    super.onReceive(context, intent);
    if (context == null || intent == null) return;
    if (!HomeWidget.ACTION_MEDIA.equals(intent.getAction())) return;
    final String media = intent.getStringExtra(HomeWidget.EXTRA_MEDIA);
    final Context app = context.getApplicationContext();
    final PendingResult pending = goAsync();
    synchronized (SEND_LOCK) {
      if (sending) {
        // v0.1.21: a second tap while the first request is still being sent is a duplicate
        // press (play/pause twice would toggle straight back). It is dropped, never queued.
        try {
          pending.finish();
        } catch (RuntimeException ignored) {
        }
        return;
      }
      sending = true;
    }
    final AppWidgetManager manager = AppWidgetManager.getInstance(app);
    new Thread(
            () -> {
              try {
                handleMedia(app, manager, media);
              } catch (RuntimeException ignored) {
                // A widget tap must never crash the launcher process.
              } finally {
                synchronized (SEND_LOCK) {
                  sending = false;
                }
                try {
                  pending.finish();
                } catch (RuntimeException ignored) {
                }
              }
            },
            "padremote-widget")
        .start();
  }

  private static final Object SEND_LOCK = new Object();
  private static boolean sending;

  /**
   * One tap = one attempt. The target PC is resolved from its own saved profile id — never the
   * app's currently active connection — and an unusable target only updates the status line (no
   * request is sent, nothing falls back to another PC).
   */
  private static void handleMedia(Context app, AppWidgetManager manager, String media) {
    int[] ids = appWidgetIds(app, manager);
    HomeWidget.Target target =
        HomeWidget.resolve(RemotePrefs.widgetProfile(app), RemotePrefs.profiles(app));
    if (!target.usable() || !HomeWidget.isAllowedMedia(media)) {
      int status = HomeWidget.statusForUnusable(target);
      RemotePrefs.setWidgetStatus(app, status, "");
      renderAll(app, manager, ids);
      return;
    }
    final String identity = HomeWidget.targetIdentity(target);
    RemotePrefs.setWidgetStatus(app, HomeWidget.STATUS_SENDING, identity);
    renderAll(app, manager, ids);
    RemoteProtocol.Request req = HomeWidget.requestFor(media);
    RemoteProtocol.Reply reply = null;
    if (req != null) {
      RemoteClient client =
          new RemoteClient(target.profile.host, target.profile.port, target.profile.token);
      reply = client.execute(req);
    }
    // v0.1.21: the chosen widget PC (or its address / token) may have changed while the request
    // was in flight — this result belongs to the old PC, so drop it.
    HomeWidget.Target current =
        HomeWidget.resolve(RemotePrefs.widgetProfile(app), RemotePrefs.profiles(app));
    if (!identity.equals(HomeWidget.targetIdentity(current))) {
      RemotePrefs.resetWidgetStatus(app);
      renderAll(app, manager, appWidgetIds(app, manager));
      return;
    }
    // Single attempt: ok → 전송됨, everything else (timeout / refused / 401 / …) → 연결 확인 필요.
    // No retry is scheduled and the failed action is dropped, so it is never sent later.
    RemotePrefs.setWidgetStatus(app, HomeWidget.statusAfter(reply), identity);
    renderAll(app, manager, appWidgetIds(app, manager));
  }

  private static int[] appWidgetIds(Context app, AppWidgetManager manager) {
    int[] ids = manager.getAppWidgetIds(new ComponentName(app, MediaWidgetProvider.class));
    return ids == null ? new int[0] : ids;
  }

  /** Re-renders every placed widget (called when the widget target PC changes in the app). */
  public static void refreshAll(Context context) {
    if (context == null) return;
    try {
      Context app = context.getApplicationContext();
      AppWidgetManager manager = AppWidgetManager.getInstance(app);
      renderAll(app, manager, appWidgetIds(app, manager));
    } catch (RuntimeException ignored) {
    }
  }

  private static void renderAll(Context app, AppWidgetManager manager, int[] ids) {
    if (ids == null) return;
    for (int id : ids) render(app, manager, id);
  }

  private static void render(Context context, AppWidgetManager manager, int id) {
    if (context == null || manager == null) return;
    Context app = context.getApplicationContext();
    HomeWidget.Target target =
        HomeWidget.resolve(RemotePrefs.widgetProfile(app), RemotePrefs.profiles(app));
    int status =
        HomeWidget.initialStatus(
            target,
            RemotePrefs.widgetStatus(app),
            RemotePrefs.widgetStatusId(app),
            RemotePrefs.widgetStatusAt(app),
            System.currentTimeMillis());

    RemoteViews rv = new RemoteViews(app.getPackageName(), R.layout.padremote_widget);
    rv.setTextViewText(R.id.widgetTarget, HomeWidget.targetLabel(target));
    rv.setTextViewText(R.id.widgetStatus, HomeWidget.statusText(status));
    rv.setTextViewText(R.id.widgetPrev, Lang.t("widget_prev"));
    rv.setTextViewText(R.id.widgetPlayPause, Lang.t("widget_play_pause"));
    rv.setTextViewText(R.id.widgetNext, Lang.t("widget_next"));

    rv.setOnClickPendingIntent(R.id.widgetPrev, mediaIntent(app, REQ_PREV, "prev"));
    rv.setOnClickPendingIntent(R.id.widgetPlayPause, mediaIntent(app, REQ_PLAY, "play_pause"));
    rv.setOnClickPendingIntent(R.id.widgetNext, mediaIntent(app, REQ_NEXT, "next"));
    rv.setOnClickPendingIntent(R.id.widgetTarget, openAppIntent(app));
    rv.setOnClickPendingIntent(R.id.widgetStatus, openAppIntent(app));
    rv.setOnClickPendingIntent(R.id.widgetRoot, openAppIntent(app));
    try {
      manager.updateAppWidget(id, rv);
    } catch (RuntimeException ignored) {
    }
  }

  private static PendingIntent mediaIntent(Context app, int requestCode, String media) {
    Intent i = new Intent(app, MediaWidgetProvider.class);
    i.setAction(HomeWidget.ACTION_MEDIA);
    i.putExtra(HomeWidget.EXTRA_MEDIA, media);
    int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    return PendingIntent.getBroadcast(app, requestCode, i, flags);
  }

  private static PendingIntent openAppIntent(Context app) {
    Intent i = new Intent(app, MainActivity.class);
    // v0.1.21: SINGLE_TOP keeps the open app's state (onNewIntent) instead of recreating it.
    i.setFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK
            | Intent.FLAG_ACTIVITY_CLEAR_TOP
            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
    return PendingIntent.getActivity(app, REQ_OPEN, i, flags);
  }
}
