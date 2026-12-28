package com.teamposhan.biomed.domain.skin

import android.graphics.Bitmap

/** Reads a patch out of an Android picture that is already the right way up. */
fun SkinPatchSampler.patch(bitmap: Bitmap, reticle: SkinPatchSampler.Reticle, mask: BooleanArray?): SkinPatchSampler.Patch =
    patch(bitmap.width, bitmap.height, bitmap::getPixel, reticle, mask)
