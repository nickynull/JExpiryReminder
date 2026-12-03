package com.jimmy.expiryreminder.ui;

import android.view.View;

import androidx.activity.ComponentActivity;
import androidx.lifecycle.ViewTreeLifecycleOwner;
import androidx.lifecycle.ViewTreeViewModelStoreOwner;
import androidx.savedstate.ViewTreeSavedStateRegistryOwner;

/**
 * 给独立 Dialog 窗口里的 ComposeView 注入三个 ViewTree owner。
 * 用 Java 而不是 Kotlin，是因为 Kotlin 2.4 对 KMP 依赖的 androidMain 类
 * （ViewTreeLifecycleOwner 等）解析不到，Java 编译器直接读 classes.jar 没有问题。
 */
public final class ToastViewOwnerHelper {
    private ToastViewOwnerHelper() {
    }

    public static void attach(View view, ComponentActivity activity) {
        ViewTreeLifecycleOwner.set(view, activity);
        ViewTreeViewModelStoreOwner.set(view, activity);
        ViewTreeSavedStateRegistryOwner.set(view, activity);
    }
}
