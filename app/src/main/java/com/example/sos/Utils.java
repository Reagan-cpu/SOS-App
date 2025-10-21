package com.example.sos; // make sure this matches your package name

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

public class Utils {

    public static Uri saveBitmapToCache(Context context, Bitmap bitmap, String fileName) {
        // Create a folder in cache directory
        File cachePath = new File(context.getCacheDir(), "images");
        if (!cachePath.exists()) {
            cachePath.mkdirs();
        }

        // Create the file
        File file = new File(cachePath, fileName);
        try (FileOutputStream stream = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 100, stream);
        } catch (IOException e) {
            e.printStackTrace();
        }

        // Return the content Uri using FileProvider
        return FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
    }
}
