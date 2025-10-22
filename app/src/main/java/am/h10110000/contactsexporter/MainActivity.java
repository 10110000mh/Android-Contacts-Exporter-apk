package am.h10110000.contactsexporter;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.ContactsContract;
import android.util.Log;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "ContactExporterApp";
    private static final String VCF_FILE_NAME = "contacts_from_adb_app.vcf";
    private static final int READ_CONTACTS_PERMISSION_CODE = 101;

    private ProgressBar progressBar;
    private TextView progressText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        progressBar = findViewById(R.id.progressBar);
        progressText = findViewById(R.id.progressText);

        Log.i(TAG, "Activity started. Checking for contact permission...");
        checkPermissionAndStart();
    }

    private void checkPermissionAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            Log.d(TAG, "DEBUG: Permission is already granted. Proceeding.");
            initiateExportProcess();
        } else {
            Log.d(TAG, "DEBUG: Permission not granted. Requesting it now.");
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.READ_CONTACTS}, READ_CONTACTS_PERMISSION_CODE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == READ_CONTACTS_PERMISSION_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "DEBUG: Permission was just granted by the user.");
                initiateExportProcess();
            } else {
                Log.e(TAG, "Permission denied by user. Cannot continue.");
                Toast.makeText(this, "Permission to read contacts is required.", Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }

    private void initiateExportProcess() {
        Log.d(TAG, "DEBUG: Now in initiateExportProcess().");
        File downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File targetFile = new File(downloadDir, VCF_FILE_NAME);

        // --- THIS IS THE CRITICAL CHECK ---
        Log.d(TAG, "DEBUG: Checking if file exists at path: " + targetFile.getAbsolutePath());
        if (targetFile.exists()) {
            Log.d(TAG, "DEBUG: File DOES exist. Showing overwrite dialog.");
            showOverwriteDialog(targetFile);
        } else {
            Log.d(TAG, "DEBUG: File does NOT exist. Starting export directly.");
            startExport(targetFile);
        }
    }

    private void showOverwriteDialog(File existingFile) {
        new AlertDialog.Builder(this)
                .setTitle("File Exists")
                .setMessage(VCF_FILE_NAME + " already exists. What would you like to do?")
                .setPositiveButton("Overwrite", (dialog, which) -> {
                    Log.d(TAG, "DEBUG: User chose OVERWRITE.");
                    startExport(existingFile);
                })
                .setNegativeButton("New Name", (dialog, which) -> {
                    Log.d(TAG, "DEBUG: User chose RENAME.");
                    startExport(getNewFileName(existingFile));
                })
                .setNeutralButton("Cancel", (dialog, which) -> {
                    Log.d(TAG, "DEBUG: User chose CANCEL.");
                    finish();
                })
                .setCancelable(false)
                .show();
    }

    // ... getNewFileName method is unchanged ...
    private File getNewFileName(File existingFile) {
        File parentDir = existingFile.getParentFile();
        String fileName = VCF_FILE_NAME.substring(0, VCF_FILE_NAME.lastIndexOf('.'));
        String extension = VCF_FILE_NAME.substring(VCF_FILE_NAME.lastIndexOf('.'));
        int count = 1;
        File newFile;
        do {
            newFile = new File(parentDir, fileName + " (" + count + ")" + extension);
            count++;
        } while (newFile.exists());
        return newFile;
    }


    private void startExport(File targetFile) {
        Log.d(TAG, "DEBUG: Starting export to file: " + targetFile.getName());
        new Thread(() -> exportContactsToVcf(this, targetFile)).start();
    }

    // ... exportContactsToVcf and openFileLocation methods are unchanged ...
    private void exportContactsToVcf(Context context, File targetFile) {
        ContentResolver cr = context.getContentResolver();
        String[] projection = new String[]{ContactsContract.Contacts.LOOKUP_KEY};
        Cursor cursor = cr.query(ContactsContract.Contacts.CONTENT_URI, projection, null, null, null);

        if (cursor == null || cursor.getCount() == 0) {
            Log.e(TAG, "Export failed: No contacts found.");
            runOnUiThread(() -> Toast.makeText(context, "Export failed: No contacts found!", Toast.LENGTH_LONG).show());
            if (cursor != null) cursor.close();
            return;
        }

        final int totalContacts = cursor.getCount();
        runOnUiThread(() -> {
            progressBar.setMax(totalContacts);
            progressText.setText("0 / " + totalContacts);
        });

        boolean exportSucceeded = false;
        try (FileWriter fw = new FileWriter(targetFile)) { // This line performs the overwrite
            int currentContact = 0;
            while (cursor.moveToNext()) {
                currentContact++;
                String lookupKey = cursor.getString(0);
                Uri vcardUri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, lookupKey);
                android.content.res.AssetFileDescriptor afd = cr.openAssetFileDescriptor(vcardUri, "r");
                if (afd == null) continue;
                try (java.io.FileInputStream fis = afd.createInputStream()) {
                    byte[] buf = new byte[8192];
                    int len;
                    while ((len = fis.read(buf)) > 0) {
                        fw.write(new String(buf, 0, len));
                    }
                }
                afd.close();

                final int progress = currentContact;
                runOnUiThread(() -> {
                    progressBar.setProgress(progress);
                    progressText.setText(progress + " / " + totalContacts);
                });
            }
            Log.i(TAG, "SUCCESS! Exported " + totalContacts + " contacts to: " + targetFile.getAbsolutePath());
            exportSucceeded = true;
        } catch (IOException e) {
            Log.e(TAG, "Error writing VCF file", e);
            runOnUiThread(() -> Toast.makeText(context, "An error occurred during export.", Toast.LENGTH_LONG).show());
            runOnUiThread(() -> Toast.makeText(context, "If you choose overwrite,\nTry deleting it manually.", Toast.LENGTH_LONG).show());
        } finally {
            cursor.close();
        }

        if (exportSucceeded) {
            runOnUiThread(() -> {
                Toast.makeText(context, "Export complete! Opening location...", Toast.LENGTH_SHORT).show();
                openFileLocation(context, targetFile);
                finish();
            });
        }
    }

    private void openFileLocation(Context context, File file) {
        try {
            Uri fileUri = FileProvider.getUriForFile(
                    context,
                    "am.h10110000.contactsexporter.fileprovider",
                    file);

            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(fileUri, "text/x-vcard");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            Intent chooser = Intent.createChooser(intent, "Open with...");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);

            context.startActivity(chooser);

        } catch (Exception e) {
            Log.e(TAG, "Error trying to open file location.", e);
            Toast.makeText(context, "Could not open file location.", Toast.LENGTH_LONG).show();
        }
    }
}