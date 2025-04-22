package com.jlab.android.nb.utils;

import android.content.Context;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.File;

public class FileProviderSupport {
    public static Uri getUriForFileSimplePath(Context context, String path) {
        return getUriForFileSimpleFile(context, new File(path));
    }

    public static Uri getUriForFileSimpleFile(Context context, File file) {
        return getUriForFile(context, context.getPackageName() + ".fileprovider", file);
    }

    public static Uri getUriForFile(Context context, String authority, File file) {
        return FileProvider.getUriForFile(context, authority, file);
    }
}
