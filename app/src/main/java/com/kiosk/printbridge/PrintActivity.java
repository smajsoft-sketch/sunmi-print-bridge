package com.kiosk.printbridge;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.widget.Toast;

import com.sunmi.peripheral.printer.InnerPrinterCallback;
import com.sunmi.peripheral.printer.InnerPrinterManager;
import com.sunmi.peripheral.printer.SunmiPrinterService;

import org.json.JSONObject;

public class PrintActivity extends Activity {

    private String pendingData;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final InnerPrinterCallback printerCallback = new InnerPrinterCallback() {
        @Override
        protected void onConnected(SunmiPrinterService service) {
            try {
                if (pendingData != null) {
                    printReceipt(service, pendingData);
                    pendingData = null;
                }
            } catch (Throwable t) {
                showToast("Greska: " + t.getMessage());
            } finally {
                try {
                    InnerPrinterManager.getInstance().unBindService(getApplicationContext(), this);
                } catch (Throwable ignored) {}
                handler.postDelayed(PrintActivity.this::finish, 300);
            }
        }

        @Override
        protected void onDisconnected() {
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

            boolean ok = InnerPrinterManager.getInstance().bindService(
                getApplicationContext(),
                printerCallback
            );
            if (!ok) {
                showToast("Sunmi servis nije dostupan");
                finish();
            }
        } catch (Throwable t) {
            showToast("Greska: " + t.getMessage());
            finish();
        }
    }

    private void printReceipt(SunmiPrinterService service, String jsonString) throws Exception {
        JSONObject data = new JSONObject(jsonString);

        String imageBase64 = data.optString("image", "");
        if (!imageBase64.isEmpty()) {
            int comma = imageBase64.indexOf(',');
            if (comma >= 0) {
                imageBase64 = imageBase64.substring(comma + 1);
            }
            byte[] imgBytes = Base64.decode(imageBase64, Base64.DEFAULT);
            Bitmap bmp = BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.length);
            if (bmp == null) {
                throw new IllegalArgumentException("Neispravna slika etikete");
            }
            service.printBitmap(bmp, null);
            service.lineWrap(3, null);
            showToast("Etiketa odstampana");
            return;
        }

        String brand = data.optString("brand", "POPIS");
        String title = data.optString("title", "ARTIKAL");
        String message = data.optString("message", "");

        StringBuilder sb = new StringBuilder();
        sb.append(brand).append("\n");
        sb.append("--------------------------------\n");
        sb.append(title).append("\n");
        sb.append("--------------------------------\n");
        if (!message.isEmpty()) {
            sb.append(message).append("\n");
        }
        sb.append("\n\n\n");

        service.printText(sb.toString(), null);
        showToast("Poslato: " + title);
    }

    private void showToast(String msg) {
        handler.post(() -> Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_LONG).show());
    }
}
