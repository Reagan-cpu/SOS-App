package com.example.sos;

import android.Manifest;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.IntentSender;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Log;
import android.util.TypedValue;
import android.view.MenuItem;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.common.api.ResolvableApiException;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.LocationSettingsRequest;
import com.google.android.gms.location.LocationSettingsResponse;
import com.google.android.gms.location.SettingsClient;
import com.google.android.gms.tasks.Task;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.gms.location.Priority;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";
    private static final int REQUEST_CODE = 11;
    private static final int REQUEST_CHECK_SETTING = 10;
    private static final int REQUEST_IMAGE_CAPTURE = 101;
    private static final int REQUEST_VIDEO_CAPTURE = 102;
    private static final int REQUEST_AUDIO_RECORD = 103;

    private ActivityResultLauncher<Intent> photoLauncher;
    private ActivityResultLauncher<Intent> videoLauncher;
    private ActivityResultLauncher<Intent> audioLauncher;
    private Uri mediaUri;

    // GPS Location variables
    private FusedLocationProviderClient fusedLocationClient;
    private Location currentLocation;

    int contactList;
    DatabaseHelper databaseHelper;

    // Updated permissions array
    String[] permissions = {
            Manifest.permission.SEND_SMS,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_FINE_LOCATION
    };

    private ImageView statusIcon;
    private TextView statusText;
    private MaterialButton startButton, stopButton;
    private MaterialCardView statusCard;
    private boolean isServiceActive = false;
    MaterialToolbar appBar;

    @Override
    protected void onStart() {
        super.onStart();
        databaseHelper = new DatabaseHelper(this);
        contactList = databaseHelper.count();
        if(contactList == 0){
            Intent intent = new Intent(this, RegisterNumberActivity.class);
            startActivity(intent);
            Toast.makeText(this, "Register at least one contact", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateServiceStatus();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        databaseHelper = new DatabaseHelper(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Check if started from service with media capture intent
        if (getIntent().getBooleanExtra("from_service", false)) {
            showMediaChoiceDialog();
        }

        // Request notification permission immediately on first launch
        requestNotificationPermissionIfNeeded();

        // Request all necessary permissions at startup
        requestAllPermissions();

        appBar = findViewById(R.id.topAppBar);
        setSupportActionBar(appBar);

        // Initialize activity result launchers
        photoLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Bitmap photo = (Bitmap) result.getData().getExtras().get("data");
                        if (photo != null) {
                            Uri photoUri = Utils.saveBitmapToCache(this, photo, "captured_photo.jpg");
                            sendMediaToContacts(photoUri); // Opens WhatsApp with media
                        }
                    } else {
                        // If user cancels, show the text-only WhatsApp option
                        sendTextOnlyEmergencyToContacts();
                    }
                });

        videoLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri videoUri = result.getData().getData();
                        if (videoUri != null) {
                            sendMediaToContacts(videoUri); // Opens WhatsApp with media
                        }
                    } else {
                        sendTextOnlyEmergencyToContacts();
                    }
                });

        audioLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri audioUri = result.getData().getData();
                        if (audioUri != null) {
                            sendMediaToContacts(audioUri); // Opens WhatsApp with media
                        }
                    } else {
                        sendTextOnlyEmergencyToContacts();
                    }
                });


        initializeViews();
        isServiceActive = isMyServiceRunning(ServiceMine.class);
        updateServiceStatus();
    }
    private void sendTextOnlyEmergencyToContacts() {
        ArrayList<ContactModel> contacts = databaseHelper.fetchData();

        if (contacts.isEmpty()) {
            Toast.makeText(this, "No emergency contacts found", Toast.LENGTH_SHORT).show();
            return;
        }

        String message = "🚨 EMERGENCY ALERT! 🚨\n\n" +
                "I NEED IMMEDIATE HELP!\n\n" +
                "Please check my location and respond urgently." +
                getLocationMessage() + "\n\n" +
                "⚠️ This is an automated emergency alert from SOS App.";

        for (ContactModel contact : contacts) {
            sendViaWhatsApp(contact.number, null,message);
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {

                // Show explanation dialog
                new AlertDialog.Builder(this)
                        .setTitle("Enable Notifications")
                        .setMessage("This app needs notification permission to alert you about emergency service status and important updates.")
                        .setPositiveButton("Allow", (dialog, which) -> {
                            ActivityCompat.requestPermissions(this,
                                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, 999);
                        })
                        .setNegativeButton("Not Now", null)
                        .show();
            }
        }
    }

    private void showMediaChoiceDialog() {
        String[] options = {"Photo", "Video", "Voice"};
        new AlertDialog.Builder(this)
                .setTitle("Send Emergency Media")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            openCamera();
                            break;
                        case 1:
                            openVideoRecorder();
                            break;
                        case 2:
                            openVoiceRecorder();
                            break;
                    }
                })
                .setCancelable(false)
                .show();
    }

    private void openCamera() {
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        photoLauncher.launch(intent);
    }

    private void openVideoRecorder() {
        Intent intent = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
        videoLauncher.launch(intent);
    }

    private void openVoiceRecorder() {
        Intent intent = new Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION);
        audioLauncher.launch(intent);
    }

    private void requestAllPermissions() {
        List<String> permissionsList = new ArrayList<>();

        // Camera and Audio permissions
        permissionsList.add(Manifest.permission.CAMERA);
        permissionsList.add(Manifest.permission.RECORD_AUDIO);

        // Storage permissions based on Android version
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) { // Android 13+
            permissionsList.add(Manifest.permission.READ_MEDIA_IMAGES);
            permissionsList.add(Manifest.permission.READ_MEDIA_VIDEO);
            permissionsList.add(Manifest.permission.READ_MEDIA_AUDIO);
        } else {
            permissionsList.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                permissionsList.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            }
        }

        // Handle "Selected Photos Access" for Android 14+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            permissionsList.add("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
        }

        // Filter out already granted permissions
        List<String> permissionsToRequest = new ArrayList<>();
        for (String permission : permissionsList) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(permission);
            }
        }

        if (!permissionsToRequest.isEmpty()) {
            ActivityCompat.requestPermissions(this,
                    permissionsToRequest.toArray(new String[0]), 200);
        }
    }

    private void initializeViews() {
        statusIcon = findViewById(R.id.statusIcon);
        statusText = findViewById(R.id.statusText);
        startButton = findViewById(R.id.start);
        stopButton = findViewById(R.id.stop);
        statusCard = findViewById(R.id.statusCard);
    }

    public void stopServiceV(View view) {
        Intent notificationIntent = new Intent(this, ServiceMine.class);
        notificationIntent.setAction("stop");
        stopService(notificationIntent);

        isServiceActive = false;
        updateServiceStatus();
        Snackbar.make(findViewById(android.R.id.content), "Service Stopped!", Snackbar.LENGTH_LONG).show();
    }

    // Get current location and send alerts
    private void getCurrentLocationAndSend() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            sendEmergencyAlertToContacts(); // Send without location if permission not granted
            return;
        }

        fusedLocationClient.getLastLocation()
                .addOnSuccessListener(location -> {
                    if (location != null) {
                        currentLocation = location;
                        Log.d(TAG, "Location obtained: " + location.getLatitude() + ", " + location.getLongitude());
                    }
                    sendEmergencyAlertToContacts();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to get location", e);
                    sendEmergencyAlertToContacts(); // Send without location if fails
                });
    }

    // Get location message for SMS/WhatsApp
    private String getLocationMessage() {
        if (currentLocation != null) {
            double lat = currentLocation.getLatitude();
            double lng = currentLocation.getLongitude();
            return "\n\n📍 My Location: https://www.google.com/maps?q=" + lat + "," + lng;
        }
        return "";
    }

    private void sendMediaToContacts(Uri mediaUri) {
        // Get location first, then send media
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.getLastLocation()
                    .addOnSuccessListener(location -> {
                        if (location != null) {
                            currentLocation = location;
                        }
                        sendMediaWithLocation(mediaUri);
                    })
                    .addOnFailureListener(e -> {
                        sendMediaWithLocation(mediaUri);
                    });
        } else {
            sendMediaWithLocation(mediaUri);
        }
    }

    private void sendMediaWithLocation(Uri mediaUri) {
        ArrayList<ContactModel> contacts = databaseHelper.fetchData();

        if (contacts.isEmpty()) {
            Toast.makeText(this, "No emergency contacts found", Toast.LENGTH_SHORT).show();
            return;
        }

        String message = "🚨 EMERGENCY ALERT! 🚨\n\n" +
                "I NEED IMMEDIATE HELP!\n\n" +
                "Please check my location and respond urgently." +
                getLocationMessage() + "\n\n" +
                "⚠️ This is an automated emergency alert from SOS App.";

        // Send via WhatsApp to each contact
        for (ContactModel contact : contacts) {
            sendViaWhatsAppWithMedia(contact.number, mediaUri, message);
        }

        Toast.makeText(this, "Sending emergency alert to " + contacts.size() + " contacts", Toast.LENGTH_LONG).show();
    }

    // ✅ For sending media (photo/video/audio) — user manually chooses contact
    private void sendViaWhatsAppWithMedia(String phoneNumber, Uri mediaUri, String message) {
        String formattedNumber = phoneNumber.replaceAll("[^0-9]", "");
        if (formattedNumber.length() == 10) formattedNumber = "91" + formattedNumber;

        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType(getMimeType(mediaUri));
        shareIntent.putExtra(Intent.EXTRA_STREAM, mediaUri);
        shareIntent.putExtra(Intent.EXTRA_TEXT, message);
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        shareIntent.setPackage("com.whatsapp");

        try {
            if (shareIntent.resolveActivity(getPackageManager()) != null) {
                startActivity(shareIntent);
            } else {
                Toast.makeText(this, "WhatsApp not installed", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Log.e(TAG, "WhatsApp media share failed", e);
            Toast.makeText(this, "Failed to share media", Toast.LENGTH_SHORT).show();
        }
    }



    // ✅ For sending a simple text alert via WhatsApp
// --- 1️⃣ Send WhatsApp Text Message Only ---
    private void sendViaWhatsApp(String phoneNumber, Uri mediaUri, String message) {
        try {
            String formattedNumber = phoneNumber.replaceAll("[^0-9]", "");
            if (formattedNumber.length() == 10) {
                formattedNumber = "91" + formattedNumber;
            }

            Intent whatsappIntent;
            if (mediaUri != null) {
                // Send media + message
                whatsappIntent = new Intent(Intent.ACTION_SEND);
                whatsappIntent.setType(getMimeType(mediaUri));
                whatsappIntent.putExtra(Intent.EXTRA_STREAM, mediaUri);
                whatsappIntent.putExtra(Intent.EXTRA_TEXT, message);
                whatsappIntent.putExtra("jid", formattedNumber + "@s.whatsapp.net");
            } else {
                // Text only
                whatsappIntent = new Intent(Intent.ACTION_VIEW);
                String url = "https://api.whatsapp.com/send?phone=" + formattedNumber +
                        "&text=" + Uri.encode(message);
                whatsappIntent.setData(Uri.parse(url));
            }

            whatsappIntent.setPackage("com.whatsapp");
            whatsappIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

            if (whatsappIntent.resolveActivity(getPackageManager()) != null) {
                startActivity(whatsappIntent);
            } else {
                sendViaSMS(phoneNumber, message);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error sending WhatsApp message", e);
            sendViaSMS(phoneNumber, message);
        }
    }




    private void sendViaSMS(String phoneNumber, String message) {
        try {
            android.telephony.SmsManager smsManager = android.telephony.SmsManager.getDefault();

            // Split message if too long
            ArrayList<String> messageParts = smsManager.divideMessage(message);
            smsManager.sendMultipartTextMessage(phoneNumber, null, messageParts, null, null);

            Log.d(TAG, "SMS sent to: " + phoneNumber);
        } catch (Exception e) {
            Log.e(TAG, "Error sending SMS", e);
            Toast.makeText(this, "Failed to send SMS to " + phoneNumber, Toast.LENGTH_SHORT).show();
        }
    }

    private String getMimeType(Uri uri) {
        String type = getContentResolver().getType(uri);
        return type != null ? type : "*/*";
    }

    public void startServiceV(View view) {
        Log.d(TAG, "startServiceV called");

        List<String> permissionList = new ArrayList<>();

        // Check basic permissions
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "Permission not granted: " + permission);
                permissionList.add(permission);
            } else {
                Log.d(TAG, "Permission granted: " + permission);
            }
        }

        // Add notification permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "Notification permission not granted");
                permissionList.add(Manifest.permission.POST_NOTIFICATIONS);
            }
        }

        if (!permissionList.isEmpty()) {
            Log.d(TAG, "Requesting permissions: " + permissionList.toString());

            // Show explanation dialog
            new AlertDialog.Builder(this)
                    .setTitle("Permissions Required")
                    .setMessage("This app needs Location and SMS permissions to send emergency alerts with your location during emergencies.")
                    .setPositiveButton("Grant Permissions", (dialog, which) -> {
                        ActivityCompat.requestPermissions(this,
                                permissionList.toArray(new String[0]), REQUEST_CODE);
                    })
                    .setNegativeButton("Cancel", (dialog, which) -> {
                        Toast.makeText(this, "Permissions are required for emergency service", Toast.LENGTH_LONG).show();
                    })
                    .show();
        } else {
            Log.d(TAG, "All permissions granted, checking location");
            checkLocationAndStartService();
        }
    }

    private void checkLocationAndStartService() {
        LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        boolean isLocationEnabled = locationManager != null &&
                locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);

        if (!isLocationEnabled) {
            Log.d(TAG, "Location not enabled, requesting...");

            LocationRequest locationRequest = new LocationRequest.Builder(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    10_000L
            ).setMinUpdateIntervalMillis(5_000L).build();

            LocationSettingsRequest.Builder builder = new LocationSettingsRequest.Builder();
            builder.addLocationRequest(locationRequest);
            builder.setAlwaysShow(true);

            SettingsClient settingsClient = LocationServices.getSettingsClient(MainActivity.this);
            Task<LocationSettingsResponse> task = settingsClient.checkLocationSettings(builder.build());

            task.addOnSuccessListener(locationSettingsResponse -> {
                Log.d(TAG, "Location enabled, starting service");
                startForegroundService();
            });

            task.addOnFailureListener(e -> {
                if (e instanceof ResolvableApiException) {
                    try {
                        ((ResolvableApiException) e).startResolutionForResult(
                                MainActivity.this, REQUEST_CHECK_SETTING);
                    } catch (IntentSender.SendIntentException ex) {
                        Log.e(TAG, "Error enabling location", ex);
                        Toast.makeText(this, "Error enabling location", Toast.LENGTH_SHORT).show();
                    }
                }
            });
        } else {
            Log.d(TAG, "Location already enabled, starting service");
            startForegroundService();
        }
    }

    private void startForegroundService() {
        Log.d(TAG, "Starting foreground service");

        Intent notificationIntent = new Intent(this, ServiceMine.class);
        notificationIntent.setAction("Start");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                getApplicationContext().startForegroundService(notificationIntent);

                // ✅ Send SMS immediately
                getCurrentLocationAndSend(); // Sends SMS to all contacts

                Snackbar.make(findViewById(android.R.id.content),
                        "Emergency Service Started! Alerts sent.", Snackbar.LENGTH_LONG).show();
                isServiceActive = true;
                updateServiceStatus();

                // Show multimedia dialog **after SMS**
                showMultimediaDialog();

            } catch (Exception e) {
                Log.e(TAG, "Error starting service", e);
                Toast.makeText(this, "Error starting service: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    // ✅ Send emergency alerts immediately with GPS location
    private void sendEmergencyAlertToContacts() {
        ArrayList<ContactModel> contacts = databaseHelper.fetchData();

        if (contacts.isEmpty()) {
            Toast.makeText(this, "No emergency contacts found", Toast.LENGTH_SHORT).show();
            return;
        }



            String message = "🚨 EMERGENCY ALERT! 🚨\n\n" +
                    "I NEED IMMEDIATE HELP!\n\n" +
                    "Please check my location and respond urgently." +
                    getLocationMessage() + "\n\n" +
                    "⚠️ This is an automated emergency alert from SOS App.";
        // Send text-only alert first (without media) with GPS location
        for (ContactModel contact : contacts) {
            sendViaWhatsApp(contact.number, null, message);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_CHECK_SETTING) {
            if (resultCode == RESULT_OK) {
                Log.d(TAG, "Location settings enabled");
                startForegroundService();
            } else {
                Log.d(TAG, "Location settings not enabled");
                Toast.makeText(this, "Location is required for emergency service", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showMultimediaDialog() {
        String[] options = {"📷 Take Photo", "🎥 Record Video", "🎤 Record Voice", "⏭️ Skip"};
        new AlertDialog.Builder(this)
                .setTitle("Send Multimedia Alert")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            checkAndOpenCameraForPhoto();
                            break;
                        case 1:
                            checkAndOpenCameraForVideo();
                            break;
                        case 2:
                            checkAndRecordVoice();
                            break;
                        case 3:
                            dialog.dismiss();
                            // Send WhatsApp text-only message after user skips
                            sendTextOnlyEmergencyToContacts();
                            break;
                    }
                })
                .setCancelable(true)
                .show();
    }

    private void checkAndOpenCameraForPhoto() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQUEST_IMAGE_CAPTURE);
        } else {
            openCameraForPhoto();
        }
    }

    private void checkAndOpenCameraForVideo() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, REQUEST_VIDEO_CAPTURE);
        } else {
            openCameraForVideo();
        }
    }

    private void checkAndRecordVoice() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_AUDIO_RECORD);
        } else {
            recordVoice();
        }
    }

    private void openCameraForPhoto() {
        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        photoLauncher.launch(intent);
    }

    private void openCameraForVideo() {
        Intent intent = new Intent(MediaStore.ACTION_VIDEO_CAPTURE);
        videoLauncher.launch(intent);
    }

    private void recordVoice() {
        Intent intent = new Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION);
        audioLauncher.launch(intent);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        Log.d(TAG, "onRequestPermissionsResult - requestCode: " + requestCode);

        if(requestCode == REQUEST_CODE) {
            boolean allGranted = true;
            List<String> deniedPermissions = new ArrayList<>();

            for(int i = 0; i < grantResults.length; i++){
                if(grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    deniedPermissions.add(permissions[i]);
                    Log.d(TAG, "Permission denied: " + permissions[i]);
                } else {
                    Log.d(TAG, "Permission granted: " + permissions[i]);
                }
            }

            if(allGranted){
                Log.d(TAG, "All permissions granted, checking location");
                checkLocationAndStartService();
            } else {
                Log.d(TAG, "Some permissions denied: " + deniedPermissions.toString());
                Toast.makeText(this,
                        "Required permissions were denied. Service cannot start.",
                        Toast.LENGTH_LONG).show();

                // Offer to go to settings
                new AlertDialog.Builder(this)
                        .setTitle("Permissions Required")
                        .setMessage("Some critical permissions were denied:\n" + deniedPermissions.toString() + "\n\nWould you like to enable them in settings?")
                        .setPositiveButton("Settings", (dialog, which) -> openAppSettings())
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        } else if(requestCode == REQUEST_IMAGE_CAPTURE || requestCode == REQUEST_VIDEO_CAPTURE || requestCode == REQUEST_AUDIO_RECORD) {
            boolean allGranted = true;
            for(int result : grantResults){
                if(result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if(allGranted){
                if(requestCode == REQUEST_IMAGE_CAPTURE) openCameraForPhoto();
                else if(requestCode == REQUEST_VIDEO_CAPTURE) openCameraForVideo();
                else if(requestCode == REQUEST_AUDIO_RECORD) recordVoice();
            } else {
                Toast.makeText(this, "Permission denied for media capture", Toast.LENGTH_SHORT).show();
            }
        } else if(requestCode == 200 || requestCode == 999) {
            // Media/notification permissions request result
            Log.d(TAG, "Media/notification permissions result received");
        }
    }

    private void openAppSettings() {
        Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void openNotificationSettings() {
        Intent intent = new Intent();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            intent.setAction(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            intent.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
        } else {
            intent.setAction(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
        }

        startActivity(intent);
    }

    private void updateServiceStatus() {
        updateStatusCard();
        updateStartButton();
        updateStopButton();
        animateStatusChange();
    }

    private void animateStatusChange() {
        statusIcon.animate()
                .scaleX(1.1f)
                .scaleY(1.1f)
                .setDuration(200)
                .withEndAction(() -> {
                    statusIcon.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .setDuration(200)
                            .start();
                })
                .start();

        statusText.animate()
                .alpha(0.5f)
                .setDuration(150)
                .withEndAction(() -> {
                    statusText.animate()
                            .alpha(1.0f)
                            .setDuration(150)
                            .start();
                })
                .start();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            onBackPressed();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void updateStatusCard(){
        TypedValue colorPrimaryContainerValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorPrimaryContainer, colorPrimaryContainerValue, true);
        int colorPrimaryContainer = ContextCompat.getColor(this, colorPrimaryContainerValue.resourceId);

        TypedValue colorOnPrimaryContainerValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnPrimaryContainer, colorOnPrimaryContainerValue, true);
        int colorOnPrimaryContainer = ContextCompat.getColor(this, colorOnPrimaryContainerValue.resourceId);

        TypedValue colorSurfaceVariantValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorSurfaceVariant, colorSurfaceVariantValue, true);
        int colorSurfaceVariant = ContextCompat.getColor(this, colorSurfaceVariantValue.resourceId);

        TypedValue colorOnSurfaceVariantValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurfaceVariant, colorOnSurfaceVariantValue, true);
        int colorOnSurfaceVariant = ContextCompat.getColor(this, colorOnSurfaceVariantValue.resourceId);

        TypedValue strokeColorValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorOutline, strokeColorValue, true);
        int strokeColor = ContextCompat.getColor(this, strokeColorValue.resourceId);

        if(isServiceActive){
            statusCard.setCardBackgroundColor(ColorStateList.valueOf(colorPrimaryContainer));
            statusCard.setStrokeWidth(0);
            statusIcon.setImageResource(R.drawable.safety_check);
            statusIcon.setColorFilter(colorOnPrimaryContainer);
            statusText.setText("Service Active");
            statusText.setTextColor(colorOnPrimaryContainer);
        } else{
            statusCard.setCardBackgroundColor(ColorStateList.valueOf(colorSurfaceVariant));
            statusCard.setStrokeWidth(0);
            statusCard.setStrokeColor(strokeColor);
            statusIcon.setImageResource(R.drawable.safety_check_off);
            statusIcon.setColorFilter(colorOnSurfaceVariant);
            statusText.setText("Service Inactive");
            statusText.setTextColor(colorOnSurfaceVariant);
        }
    }

    private void updateStartButton(){
        TypedValue colorPrimaryValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorPrimary, colorPrimaryValue, true);
        int colorPrimary = ContextCompat.getColor(this, colorPrimaryValue.resourceId);

        TypedValue colorOnPrimaryValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnPrimary, colorOnPrimaryValue, true);
        int colorOnPrimary = ContextCompat.getColor(this, colorOnPrimaryValue.resourceId);

        TypedValue colorSurfaceVariantValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorSurfaceVariant, colorSurfaceVariantValue, true);
        int colorSurfaceVariant = ContextCompat.getColor(this, colorSurfaceVariantValue.resourceId);

        TypedValue colorOnSurfaceVariantValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurfaceVariant, colorOnSurfaceVariantValue, true);
        int colorOnSurfaceVariant = ContextCompat.getColor(this, colorOnSurfaceVariantValue.resourceId);

        TypedValue strokeColorValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorOutline, strokeColorValue, true);
        int strokeColor = ContextCompat.getColor(this, strokeColorValue.resourceId);

        if(isServiceActive){
            startButton.setEnabled(false);
            startButton.setStrokeWidth(1);
            startButton.setStrokeColor(ColorStateList.valueOf(strokeColor));
            startButton.setBackgroundTintList(ColorStateList.valueOf(colorSurfaceVariant));
            startButton.setIconTint(ColorStateList.valueOf(colorOnSurfaceVariant));
            startButton.setTextColor(colorOnSurfaceVariant);
            startButton.setText("Monitoring Active");
        } else{
            startButton.setEnabled(true);
            startButton.setStrokeWidth(0);
            startButton.setBackgroundTintList(ColorStateList.valueOf(colorPrimary));
            startButton.setIconTint(ColorStateList.valueOf(colorOnPrimary));
            startButton.setTextColor(colorOnPrimary);
            startButton.setText("Start Monitoring");
        }
    }

    private void updateStopButton(){
        TypedValue colorSurfaceVariantValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorSurfaceVariant, colorSurfaceVariantValue, true);
        int colorSurfaceVariant = ContextCompat.getColor(this, colorSurfaceVariantValue.resourceId);

        TypedValue colorOnSurfaceVariantValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnSurfaceVariant, colorOnSurfaceVariantValue, true);
        int colorOnSurfaceVariant = ContextCompat.getColor(this, colorOnSurfaceVariantValue.resourceId);

        TypedValue colorErrorValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorError, colorErrorValue, true);
        int colorError = ContextCompat.getColor(this, colorErrorValue.resourceId);

        TypedValue colorOnErrorValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorOnError, colorOnErrorValue, true);
        int colorOnError = ContextCompat.getColor(this, colorOnErrorValue.resourceId);

        TypedValue strokeColorValue = new TypedValue();
        getTheme().resolveAttribute(com.google.android.material.R.attr.colorOutline, strokeColorValue, true);
        int strokeColor = ContextCompat.getColor(this, strokeColorValue.resourceId);

        if(isServiceActive){
            stopButton.setEnabled(true);
            stopButton.setStrokeWidth(0);
            stopButton.setBackgroundTintList(ColorStateList.valueOf(colorError));
            stopButton.setIconTint(ColorStateList.valueOf(colorOnError));
            stopButton.setTextColor(colorOnError);
            stopButton.setText("Stop Monitoring");
        } else{
            stopButton.setEnabled(false);
            stopButton.setStrokeWidth(1);
            stopButton.setStrokeColor(ColorStateList.valueOf(strokeColor));
            stopButton.setBackgroundTintList(ColorStateList.valueOf(colorSurfaceVariant));
            stopButton.setIconTint(ColorStateList.valueOf(colorOnSurfaceVariant));
            stopButton.setTextColor(colorOnSurfaceVariant);
            stopButton.setText("Monitoring Inactive");
        }
    }

    private boolean isMyServiceRunning(Class<?> serviceClass) {
        ActivityManager manager = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        for (ActivityManager.RunningServiceInfo service : manager.getRunningServices(Integer.MAX_VALUE)) {
            if (serviceClass.getName().equals(service.service.getClassName())) {
                return true;
            }
        }
        return false;
    }
}