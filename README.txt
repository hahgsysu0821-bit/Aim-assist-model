CAO QUET - Motion + Model lai
Cach build:
1. Mo thu muc CaoQuet bang Android Studio
2. Chep file efficientdet_lite0.tflite vao app/src/main/assets/
3. Sync Gradle, Run
Cach dung:
1. Mo app, bam 1,2,3 theo thu tu. Cho quay man hinh bam Bat dau
2. Vao game, bam menu noi, bam BAT QUET
3. Doi che do NGUOI / TAT CA bang nut tren menu noi
Chinh:
- An lung tung: tang threshold trong Detector.java tu 28 len 35-40
- An cham: giam 700 xuong 400 trong CaptureService.java cho lastTap
- Muon nhay hon: giam setScoreThreshold 0.5f xuong 0.4f trong PersonChecker.java
