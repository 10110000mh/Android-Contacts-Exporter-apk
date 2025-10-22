# APK / ADB Contact Exporter

A simple app to back up all your phone contacts to a `.vcf` file.

## Easy Way (On Your Phone)

1.  Get the `app-debug.apk` file onto your phone.
2.  Tap the file and choose **Install**.
3.  Open the "Contact Exporter" app.
4.  Tap **Allow** when it asks for contact permission.
5.  The app will back up your contacts and show you the file when it's done.

## Fast Way (From Your Computer with ADB)

Run these commands in your terminal.

```bash
# 1. Install the App (make sure you are in the folder with the APK)
adb install -r ContactsExporter.apk

# 2. Grant Permission (only needs to be done once)
adb shell pm grant am.h10110000.contactsexporter android.permission.READ_CONTACTS

# 3. Run the Export
adb shell am start -n am.h10110000.contactsexporter/.MainActivity

# After the export finishes on your phone, pull the file to your computer
# 4. Pull the backup file
adb pull /sdcard/Download/contacts_from_adb_app.vcf .
```

If you chose to **Rename** the file on your phone, you may need to find its name first with `adb shell ls /sdcard/Download/`.
