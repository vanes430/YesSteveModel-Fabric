package com.elfmcys.ysm.buffer;

import java.nio.ByteBuffer;

import java.lang.ref.Reference;

public final class UniBufferIO {
    private UniBufferIO() {}

    public static void copy(UniBuffer source, int sourceOffset, UniBuffer target, int targetOffset, int length) {
        try {
            checkRange(source.size(), sourceOffset, length);
            checkRange(target.size(), targetOffset, length);
            if (length == 0) {
                return;
            }
            if (source instanceof ArrayBuffer sourceArray) {
                var sourceIndex = sourceArray.arrayOffset() + sourceOffset;
                if (target instanceof ArrayBuffer targetArray) {
                    System.arraycopy(sourceArray.array(), sourceIndex, targetArray.array(),
                        targetArray.arrayOffset() + targetOffset, length);
                } else {
                    var view = target.nio();
                    view.position(targetOffset);
                    view.put(sourceArray.array(), sourceIndex, length);
                }
                return;
            }
            var sourceView = source.nio();
            sourceView.position(sourceOffset).limit(sourceOffset + length);
            if (target instanceof ArrayBuffer targetArray) {
                sourceView.get(targetArray.array(), targetArray.arrayOffset() + targetOffset, length);
            } else {
                var targetView = target.nio();
                targetView.position(targetOffset);
                targetView.put(sourceView);
            }
        } finally {
            Reference.reachabilityFence(source);
            Reference.reachabilityFence(target);
        }
    }

    public static boolean equals(UniBuffer source, int sourceOffset, byte[] target, int targetOffset, int length) {
        try {
            checkRange(source.size(), sourceOffset, length);
            checkRange(target.length, targetOffset, length);
            if (source instanceof ArrayBuffer array) {
                var sourceIndex = array.arrayOffset() + sourceOffset;
                for (var index = 0; index < length; index++) {
                    if (array.array()[sourceIndex + index] != target[targetOffset + index]) {
                        return false;
                    }
                }
                return true;
            }
            var view = source.nio();
            for (var index = 0; index < length; index++) {
                if (view.get(sourceOffset + index) != target[targetOffset + index]) {
                    return false;
                }
            }
            return true;
        } finally {
            Reference.reachabilityFence(source);
            Reference.reachabilityFence(target);
        }
    }

    public static boolean equals(UniBuffer left, int leftOffset, UniBuffer right, int rightOffset, int length) {
        try {
            checkRange(left.size(), leftOffset, length);
            checkRange(right.size(), rightOffset, length);
            for (var index = 0; index < length; index++) {
                if (get(left, leftOffset + index) != get(right, rightOffset + index)) {
                    return false;
                }
            }
            return true;
        } finally {
            Reference.reachabilityFence(left);
            Reference.reachabilityFence(right);
        }
    }

    private static byte get(UniBuffer buffer, int index) {
        if (buffer instanceof ArrayBuffer array) {
            return array.array()[array.arrayOffset() + index];
        }
        return buffer.nio().get(index);
    }

    private static void checkRange(int size, int offset, int length) {
        if (offset < 0 || length < 0 || offset > size - length) {
            throw new IndexOutOfBoundsException();
        }
    }
}
