package com.example.sos;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.DynamicColors;

public class HomeActivity extends AppCompatActivity {

    // Use MaterialCardView for stacked cards
    MaterialCardView registerContact, editMessage, sosguid, helpline, showContact, Info, btnSosService;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DynamicColors.applyToActivitiesIfAvailable(getApplication());
        setContentView(R.layout.activity_home);

        // Initialize all MaterialCardViews
        registerContact = findViewById(R.id.registerContact);
        editMessage = findViewById(R.id.editMessage);
        btnSosService = findViewById(R.id.btnSosService);
        sosguid = findViewById(R.id.sosguid);
        helpline = findViewById(R.id.helpline);
        Info = findViewById(R.id.Info);
        showContact = findViewById(R.id.showContact);

        // Add click listeners
        registerContact.setOnClickListener(v -> {
            Intent intent = new Intent(HomeActivity.this, RegisterNumberActivity.class);
            startActivity(intent);
        });

        editMessage.setOnClickListener(v -> {
            Intent intent = new Intent(HomeActivity.this, EditMessageActivity.class);
            startActivity(intent);
        });

        btnSosService.setOnClickListener(v -> {
            Intent intent = new Intent(HomeActivity.this, MainActivity.class);
            startActivity(intent);
        });

        sosguid.setOnClickListener(v -> {
            Intent intent = new Intent(HomeActivity.this, Guide.class);
            startActivity(intent);
        });

        helpline.setOnClickListener(v -> {
            Intent intent = new Intent(HomeActivity.this, SosCall.class);
            startActivity(intent);
        });

        Info.setOnClickListener(v -> {
            Intent intent = new Intent(HomeActivity.this, Instructions.class);
            startActivity(intent);
        });

        showContact.setOnClickListener(v -> {
            Intent intent = new Intent(HomeActivity.this, ShowContact.class);
            startActivity(intent);
        });
    }
}
