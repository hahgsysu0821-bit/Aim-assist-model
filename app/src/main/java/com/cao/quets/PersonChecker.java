package com.cao.quets;

import android.content.Context;
import android.graphics.Bitmap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.task.core.BaseOptions;
import org.tensorflow.lite.task.vision.detector.Detection;
import org.tensorflow.lite.task.vision.detector.ObjectDetector;

public class PersonChecker {
    private ObjectDetector detector;
    private ExecutorService executor = Executors.newSingleThreadExecutor();

    public PersonChecker(Context context) {
        try {
            BaseOptions base = BaseOptions.builder().setNumThreads(4).useNnapi().build();
            ObjectDetector.ObjectDetectorOptions options = ObjectDetector.ObjectDetectorOptions.builder()
                    .setBaseOptions(base)
                    .setMaxResults(1)
                    .setScoreThreshold(0.4f)
                    .build();
            detector = ObjectDetector.createFromFileAndOptions(context, "efficientdet_lite0.tflite", options);
        } catch (Exception e) {
            try {
                detector = ObjectDetector.createFromFileAndOptions(context, "efficientdet_lite0.tflite",
                        ObjectDetector.ObjectDetectorOptions.builder().setMaxResults(1).setScoreThreshold(0.4f).build());
            } catch (Exception ex) {
                detector = null;
            }
        }
    }

    public boolean isPerson(Bitmap crop) {
        if (detector == null || crop == null) return true;
        try {
            if (crop.getWidth() < 40 || crop.getHeight() < 40) return true;
            float ratio = (float) crop.getHeight() / (float) crop.getWidth();
            if (ratio < 0.4f || ratio > 4.0f) return false;
            Bitmap small = Bitmap.createScaledBitmap(crop, 160, 160, false);
            TensorImage image = TensorImage.fromBitmap(small);
            small.recycle();
            Future<List<Detection>> f = executor.submit(() -> detector.detect(image));
            List<Detection> results = f.get(40, TimeUnit.MILLISECONDS);
            if (results == null) return false;
            for (Detection d : results) {
                if (d.getCategories() != null && !d.getCategories().isEmpty()) {
                    String label = d.getCategories().get(0).getLabel();
                    float score = d.getCategories().get(0).getScore();
                    if (label.equals("person") && score > 0.4f) return true;
                }
            }
            return false;
        } catch (Exception e) {
            return true;
        }
    }

    public boolean isPersonFast(Bitmap crop) {
        if (crop == null) return false;
        if (crop.getWidth() < 60 && crop.getHeight() < 60) return true;
        return isPerson(crop);
    }
}
