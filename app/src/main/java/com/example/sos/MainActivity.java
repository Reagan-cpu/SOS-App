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
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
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
import java.io.File;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_CODE = 11;
    private static final int REQUEST_CHECK_SETTING = 10;

    private static final int REQUEST_IMAGE_CAPTURE = 101;
    private static final int REQUEST_VIDEO_CAPTURE = 102;
    private static final int REQUEST_AUDIO_RECORD = 103;
    private ActivityResultLauncher<Intent> photoLauncher;
    private ActivityResultLauncher<Intent> videoLauncher;
    private ActivityResultLauncher<Intent> audioLauncher;
    private Uri mediaUri;

    int contactList;
    DatabaseHelper databaseHelper;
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

        if (getIntent().getBooleanExtra("from_service", false)) {
            showMediaChoiceDialog();
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
            requestAllPermissions();
        }

        appBar = findViewById(R.id.topAppBar);
        setSupportActionBar(appBar);
        photoLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        // Get the captured image as a small Bitmap
                        Bitmap photo = (Bitmap) result.getData().getExtras().get("data");
                        if (photo != null) {
                            // Save bitmap to temporary file and get Uri
                            Uri photoUri = Utils.saveBitmapToCache(this, photo, "captured_photo.jpg");
                            // Send to all emergency contacts
                            sendMediaToContacts(photoUri);
                            Toast.makeText(this, "Photo captured and sent!", Toast.LENGTH_SHORT).show();
                        }
                    }
                });

        videoLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri videoUri = result.getData().getData();
                        if (videoUri != null) {
                            sendMediaToContacts(videoUri);
                            Toast.makeText(this, "Video recorded and sent!", Toast.LENGTH_SHORT).show();
                        }
                    }
                });

        audioLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri audioUri = result.getData().getData();
                        if (audioUri != null) {
                            sendMediaToContacts(audioUri);
                            Toast.makeText(this, "Audio recorded and sent!", Toast.LENGTH_SHORT).show();
                        }
                    }
                });

        initializeViews();
        isServiceActive = isMyServiceRunning(ServiceMine.class);
        updateServiceStatus();

        if (getIntent().getBooleanExtra("from_service", false)) {
            showMediaChoiceDialog();
        }


    }

    private void showMediaChoiceDialog() {
        String[] options = {"Photo", "Video", "Voice"};
        new AlertDialog.Builder(this)
                .setTitle("Send Emergency Media")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            openCamera(); // Take photo
                            break;
                        case 1:
                            openVideoRecorder(); // Record video
                            break;
                        case 2:
                            openVoiceRecorder(); // Record audio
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
        String[] permissions = {
                Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
        };
        ActivityCompat.requestPermissions(this, permissions, 200);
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

    }

    private void sendMediaToContacts(Uri mediaUri) {
        if (mediaUri == null) {
            Toast.makeText(this, "No media selected to send", Toast.LENGTH_SHORT).show();
            return;
        }

        // Get all saved contacts from SQLite
        ArrayList<ContactModel> contacts = databaseHelper.fetchData();

        if (contacts.isEmpty()) {
            Toast.makeText(this, "No emergency contacts found", Toast.LENGTH_SHORT).show();
            return;
        }

        // Combine all contact numbers into a single message text
        StringBuilder numbers = new StringBuilder();
        for (ContactModel contact : contacts) {
            numbers.append(contact.number).append(";");
        }

        // Create an Intent to send media
        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.setType(getMimeType(mediaUri));
        sendIntent.putExtra(Intent.EXTRA_STREAM, mediaUri);
        sendIntent.putExtra(Intent.EXTRA_TEXT, "🚨 Emergency! Please help me! My current location and alert media are attached.");
        sendIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        Intent chooser = Intent.createChooser(sendIntent, "Send Emergency Media via");
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(chooser);

    }

    private String getMimeType(Uri uri) {
        String type = getContentResolver().getType(uri);
        return type != null ? type : "*/*";
    }




    public void startServiceV(View view) {
        List<String> permissionList = new ArrayList<>();
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                permissionList.add(permission);
            }
        }

        if (!permissionList.isEmpty()) {
            ActivityCompat.requestPermissions(this, permissionList.toArray(new String[0]), REQUEST_CODE);
        } else {
            LocationManager locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
            boolean isLocationEnabled = locationManager != null && locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);

            if (!isLocationEnabled) {
                LocationRequest locationRequest = new LocationRequest.Builder(
                        Priority.PRIORITY_HIGH_ACCURACY,
                        10_000L // interval
                ).setMinUpdateIntervalMillis(5_000L)
                        .build();

                LocationSettingsRequest.Builder builder = new LocationSettingsRequest.Builder();
                builder.addLocationRequest(locationRequest);
                builder.setAlwaysShow(true);

                SettingsClient settingsClient = LocationServices.getSettingsClient(MainActivity.this);
                Task<LocationSettingsResponse> task = settingsClient.checkLocationSettings(builder.build());

                task.addOnFailureListener(MainActivity.this, e -> {
                    if (e instanceof ResolvableApiException) {
                        try {
                            ((ResolvableApiException) e).startResolutionForResult(MainActivity.this, REQUEST_CHECK_SETTING);
                        } catch (IntentSender.SendIntentException ex) {
                            throw new RuntimeException(ex);
                        }
                    }
                });
            } else {
                Intent notificationIntent = new Intent(this, ServiceMine.class);
                notificationIntent.setAction("Start");
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    getApplicationContext().startForegroundService(notificationIntent);
                    Snackbar.make(findViewById(android.R.id.content),"Service Started!", Snackbar.LENGTH_LONG).show();
                    isServiceActive = true;
                    updateServiceStatus();

                    // Show media capture dialog after service starts
                    showMultimediaDialog();
                }
            }
        }
    }

    private void showMultimediaDialog() {
        String[] options = {"Photo", "Video", "Voice", "Skip"};
        new AlertDialog.Builder(this)
                .setTitle("Send Multimedia Alert")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0: checkAndOpenCameraForPhoto(); break;
                        case 1: checkAndOpenCameraForVideo(); break;
                        case 2: checkAndRecordVoice(); break;
                        case 3: dialog.dismiss(); break;
                    }
                }).show();
    }

    private void checkAndOpenCameraForPhoto() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_IMAGE_CAPTURE);
        } else { openCameraForPhoto(); }
    }

    private void checkAndOpenCameraForVideo() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_VIDEO_CAPTURE);
        } else { openCameraForVideo(); }
    }

    private void checkAndRecordVoice() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_AUDIO_RECORD);
        } else { recordVoice(); }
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

        if(requestCode == REQUEST_CODE || requestCode == REQUEST_IMAGE_CAPTURE || requestCode == REQUEST_VIDEO_CAPTURE || requestCode == REQUEST_AUDIO_RECORD){
            boolean allGranted = true;
            for(int result : grantResults){
                if(result != PackageManager.PERMISSION_GRANTED) { allGranted = false; break; }
            }
            if(allGranted){
                if(requestCode ==  REQUEST_IMAGE_CAPTURE) openCameraForPhoto();
                else if(requestCode ==REQUEST_VIDEO_CAPTURE) openCameraForVideo();
                else if(requestCode == REQUEST_AUDIO_RECORD) recordVoice();
            } else {
                Toast.makeText(this, "Permission denied", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // --- Keep all your existing UI update methods (updateServiceStatus, updateStatusCard, updateStartButton, updateStopButton, animateStatusChange, isMyServiceRunning) unchanged ---

private void openAppSettings() {
        Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void updateServiceStatus() {
        updateStatusCard();
        updateStartButton();
        updateStopButton();

        // Animate the status change
        animateStatusChange();
    }

    // Animate status changes for better UX
    private void animateStatusChange() {
        // Scale animation for status icon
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

        // Fade animation for status text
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
            onBackPressed(); // or finish();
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
            stopButton.setText("Monitoring Deactive");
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