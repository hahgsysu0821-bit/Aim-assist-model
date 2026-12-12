package com.cao.quets;

import android.graphics.Bitmap;
import java.util.ArrayDeque;
import java.util.Queue;

public class Detector {
    private int[] prevGray;
    private int prevW;
    private int prevH;
    private boolean onlyPerson = true;
    private int threshold = 28;

    public void setOnlyPerson(boolean b) {
        onlyPerson = b;
    }

    public void setThreshold(int t) {
        threshold = t;
    }

    public int[] detect(Bitmap bmp) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int[] pixels = new int[w * h];
        bmp.getPixels(pixels, 0, w, 0, 0, w, h);
        int[] gray = new int[w * h];
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            int r = (p >> 16) & 0xff;
            int g = (p >> 8) & 0xff;
            int b = p & 0xff;
            gray[i] = (r + g + b) / 3;
        }
        if (prevGray == null || prevW != w || prevH != h) {
            prevGray = gray;
            prevW = w;
            prevH = h;
            return null;
        }
        int block = 10;
        int bw = w / block;
        int bh = h / block;
        boolean[][] move = new boolean[bh][bw];
        int moveCount = 0;
        for (int by = 0; by < bh; by++) {
            for (int bx = 0; bx < bw; bx++) {
                int sum = 0;
                int cnt = 0;
                for (int y = by * block; y < Math.min((by + 1) * block, h); y++) {
                    for (int x = bx * block; x < Math.min((bx + 1) * block, w); x++) {
                        int idx = y * w + x;
                        int diff = gray[idx] - prevGray[idx];
                        if (diff < 0) {
                            diff = -diff;
                        }
                        sum += diff;
                        cnt++;
                    }
                }
                int avg = cnt > 0 ? sum / cnt : 0;
                if (avg > threshold) {
                    move[by][bx] = true;
                    moveCount++;
                }
            }
        }
        prevGray = gray;
        if (moveCount > bw * bh * 0.4) {
            return null;
        }
        if (moveCount < 3) {
            return null;
        }
        boolean[][] visited = new boolean[bh][bw];
        int[] best = null;
        int bestScore = 0;
        for (int sy = 0; sy < bh; sy++) {
            for (int sx = 0; sx < bw; sx++) {
                if (!move[sy][sx] || visited[sy][sx]) {
                    continue;
                }
                Queue<int[]> q = new ArrayDeque<>();
                q.add(new int[]{sx, sy});
                visited[sy][sx] = true;
                int minX = sx;
                int maxX = sx;
                int minY = sy;
                int maxY = sy;
                int cnt = 0;
                while (!q.isEmpty()) {
                    int[] cur = q.poll();
                    int cx = cur[0];
                    int cy = cur[1];
                    cnt++;
                    if (cx < minX) {
                        minX = cx;
                    }
                    if (cx > maxX) {
                        maxX = cx;
                    }
                    if (cy < minY) {
                        minY = cy;
                    }
                    if (cy > maxY) {
                        maxY = cy;
                    }
                    int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                    for (int[] d : dirs) {
                        int nx = cx + d[0];
                        int ny = cy + d[1];
                        if (nx >= 0 && nx < bw && ny >= 0 && ny < bh && move[ny][nx] && !visited[ny][nx]) {
                            visited[ny][nx] = true;
                            q.add(new int[]{nx, ny});
                        }
                    }
                }
                int wBlocks = maxX - minX + 1;
                int hBlocks = maxY - minY + 1;
                if (cnt < 3) {
                    continue;
                }
                if (wBlocks > 6 || hBlocks > 12) {
                    continue;
                }
                if (onlyPerson) {
                    if (hBlocks < 2) {
                        continue;
                    }
                    float ratio = (float) hBlocks / (float) wBlocks;
                    if (ratio < 1.1f) {
                        continue;
                    }
                }
                if (cnt > bestScore) {
                    bestScore = cnt;
                    int cx = (minX + maxX) / 2 * block + block / 2;
                    int cy = (minY + maxY) / 2 * block + block / 2;
                    best = new int[]{cx, cy};
                }
            }
        }
        return best;
    }
}
