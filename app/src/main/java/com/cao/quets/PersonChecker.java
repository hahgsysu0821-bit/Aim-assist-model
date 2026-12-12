package com.cao.quets;

import android.content.Context;
import android.graphics.Bitmap;
import java.util.List;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.task.vision.detector.Detection;
import org.tensorflow.lite.task.vision.detector.ObjectDetector;

public class PersonChecker {
    private ObjectDetector detector;

    public PersonChecker(Context context) {
        try {
            ObjectDetector.ObjectDetectorOptions options = ObjectDetector.ObjectDetectorOptions.builder().setMaxResults(3).setScoreThreshold(0.5f).build();
            detector = ObjectDetector.createFromFileAndOptions(context, "efficientdet_lite0.tflite", options);
        } catch (Exception e) {
            detector = null;
        }
    }

    public boolean isPerson(Bitmap crop) {
        if (detector == null || crop == null) {
            return true;
        }
        try {
            TensorImage image = TensorImage.fromBitmap(crop);
            List<Detection> results = detector.detect(image);
            for (Detection d : results) {
                if (d.getCategories() != null && !d.getCategories().isEmpty()) {
                    String label = d.getCategories().get(0).getLabel();
                    float score = d.getCategories().get(0).getScore();
                    if (label.equals("person") && score > 0.5f) {
                        return true;
                    }
                }
            }
            return false;
        } catch (Exception e) {
            return true;
        }
    }
}
