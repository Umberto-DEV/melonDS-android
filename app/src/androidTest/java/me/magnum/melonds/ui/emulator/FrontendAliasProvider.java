package me.magnum.melonds.ui.emulator;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import java.io.FileNotFoundException;
import java.util.Objects;
import java.util.UUID;

/** Test APK only. Exposes the same descriptor under a non-SAF authority, never a caller-supplied path. */
public final class FrontendAliasProvider extends ContentProvider {
    public static final class GrantReceiver extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            String test = context.getPackageName();
            if (!isOrderedBroadcast() || !test.endsWith(".test")) return;
            Uri root = Uri.parse("content://" + test + ".frontend-fixture");
            if ("grant".equals(intent.getAction())) {
                context.grantUriPermission(test.substring(0, test.length() - 5), root,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
            } else if ("revoke".equals(intent.getAction())) {
                context.revokeUriPermission(root, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else return;
            setResultCode(Activity.RESULT_OK);
        }
    }

    private Uri source(Uri alias) {
        String id = UUID.fromString(alias.getPathSegments().get(0)).toString();
        return DocumentsContract.buildDocumentUri(
                Objects.requireNonNull(getContext()).getPackageName() + ".bios-guided-fixture", id);
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "application/octet-stream"; }

    @Override public Cursor query(Uri uri, String[] projection, String sel, String[] args, String order) {
        return Objects.requireNonNull(getContext()).getContentResolver()
                .query(source(uri), projection, null, null, null);
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Read-only fixture");
        return Objects.requireNonNull(getContext()).getContentResolver().openFileDescriptor(source(uri), "r");
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String sel, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String sel, String[] args) { throw new UnsupportedOperationException(); }
}
