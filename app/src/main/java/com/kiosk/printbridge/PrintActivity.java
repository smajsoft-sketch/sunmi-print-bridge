package com.kiosk.printbridge;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;
import android.widget.Toast;

import org.json.JSONObject;

import woyou.aidlservice.jiuiv5.IWoyouService;

public class PrintActivity extends Activity {

    private static final String TAG = "SunmiPrintBridge";
    private IWoyouService printerService;
    private String pendingData;
    private boolean isBound = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            try {
                printerService = IWoyouService.Stub.asInterface(service);
                if (pendingData != null) {
                    printReceipt(pendingData);
                    pendingData = null;
                }
            } catch (Throwable t) {
                Log.e(TAG, "Service callback error", t);
                showToast("Greska: " + t.getMessage());
            } finally {
                handler.postDelayed(PrintActivity.this::finish, 300);
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            printerService = null;
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        try {
            Uri uri = getIntent() != null ? getIntent().getData() : null;
            if (uri == null) {
                finish();
                return;
            }

            String base64Data = uri.getQueryParameter("data");
            if (base64Data == null || base64Data.isEmpty()) {
                showToast("Nema data parametra");
                finish();
                return;
            }

            base64Data = base64Data.replace(' ', '+');
            byte[] decoded = Base64.decode(base64Data, Base64.DEFAULT);
            pendingData = new String(decoded, "UTF-8");

            Intent intent = new Intent();
            intent.setPackage("woyou.aidlservice.jiuiv5");
            intent.setAction("woyou.aidlservice.jiuiv5.IWoyouService");
            isBound = bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE);

            if (!isBound) {
                showToast("Sunmi servis za stampu nije dostupan");
                finish();
                return;
            }

            // Sigurnosni izlaz ako servis ne odgovori za 5 sekundi
            handler.postDelayed(() -> {
                if (!isFinishing()) {
                    showToast("Isteklo vreme cekanja stampaca");
                    finish();
                }
            }, 5000);
        } catch (Throwable t) {
            Log.e(TAG, "onCreate error", t);
            showToast("Greska: " + t.getMessage());
            finish();
        }
    }

    private void printReceipt(String jsonString) {
        try {
            JSONObject data = new JSONObject(jsonString);

            printerService.printerInit(null);

            printerService.setAlignment(1, null);
            printerService.printTextWithFont(
                data.optString("brand", "Bank") + "\n",
                "", 32, null
            );

            printerService.setAlignment(0, null);
            printerService.printText("--------------------------------\n", null);

            printerService.setAlignment(1, null);
            printerService.setFontSize(28, null);
            printerService.printText(
                data.optString("title", "Receipt") + "\n",
                null
            );

            printerService.setAlignment(0, null);
            printerService.printText("--------------------------------\n", null);

            printerService.setFontSize(24, null);

            if (data.has("status")) {
                printerService.printText("Status: " + data.optString("status") + "\n", null);
            }

            if (data.has("ticketId")) {
                printerService.setFontSize(28, null);
                printerService.printText("Ticket: " + data.optString("ticketId") + "\n", null);
                printerService.setFontSize(24, null);
            }

            if (data.has("date")) {
                printerService.printText("Date: " + data.optString("date") + "\n", null);
            }

            if (data.has("message")) {
                printerService.printText("\n" + data.optString("message") + "\n", null);
            }

            printerService.printText("--------------------------------\n", null);
            printerService.setAlignment(1, null);
            printerService.printText("Thank you\n", null);

            printerService.lineWrap(4, null);
        } catch (Throwable t) {
            Log.e(TAG, "Print failed", t);
            showToast("Stampa neuspesna: " + t.getMessage());
        }
    }

    private void showToast(String msg) {
        handler.post(() -> Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_LONG).show());
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (isBound) {
            try {
                unbindService(serviceConnection);
            } catch (Exception ignored) {}
            isBound = false;
        }
        super.onDestroy();
    }
}
