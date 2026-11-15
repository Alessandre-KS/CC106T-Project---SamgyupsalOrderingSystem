/*
 * Project: Samgyupsal Ordering System
 * Package: com.example.samgyupsalorderingsystem
 * Course: CC106 Application Development & Emerging Technologies
 * Description: Custom QR Camera Capture Activity locked to upright portrait mode.
 * Author: Maew
 */

package com.example.samgyupsalorderingsystem;

import com.journeyapps.barcodescanner.CaptureActivity;

/**
 * TO LOCK QR CAMERA SCANNER TO PORTRAIT ORIENTATION
 * Inherits all camera scanning functionality from ZXing CaptureActivity,
 * ensuring the camera viewfinder opens vertically instead of landscape.
 */
public class PortraitCaptureActivity extends CaptureActivity {
}
