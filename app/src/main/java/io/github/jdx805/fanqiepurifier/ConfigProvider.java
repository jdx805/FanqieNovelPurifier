package io.github.jdx805.fanqiepurifier;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.Process;

/** 仅供宿主 com.dragon.read 与本模块读取设置快照。 */
public final class ConfigProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (!"settings".equals(method) || !callerAllowed()) return null;
        Context ctx = getContext();
        if (ctx == null) return null;
        return Config.toBundle(ctx.getSharedPreferences(Config.PREFS, Context.MODE_PRIVATE));
    }

    private boolean callerAllowed() {
        try {
            int uid = Binder.getCallingUid();
            if (uid == Process.myUid()) return true;
            Context ctx = getContext();
            if (ctx == null) return false;
            String[] pkgs = ctx.getPackageManager().getPackagesForUid(uid);
            if (pkgs == null) return false;
            for (String p : pkgs) {
                if ("com.dragon.read".equals(p) || "io.github.jdx805.fanqiepurifier".equals(p)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
