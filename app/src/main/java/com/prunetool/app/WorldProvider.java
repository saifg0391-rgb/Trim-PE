package com.prunetool.app;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;

/** Shares saved worlds with a link that ends in the real .mcworld file name. */
public class WorldProvider extends ContentProvider {
    private File file(Uri uri) {
        return new File(new File(Environment.getExternalStorageDirectory(), "Trim PE"),
                new File(uri.getLastPathSegment()).getName());
    }
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "application/octet-stream"; }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) {
        String[] columns = p != null ? p : new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        Object[] row = new Object[columns.length];
        for (int i = 0; i < columns.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i] = file(uri).getName();
            if (OpenableColumns.SIZE.equals(columns[i])) row[i] = file(uri).length();
        }
        MatrixCursor c = new MatrixCursor(columns);
        c.addRow(row);
        return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
