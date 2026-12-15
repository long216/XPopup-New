package com.lxj.xpopup.core;

import android.content.Context;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsAnimationCompat;
import androidx.core.view.WindowInsetsCompat;
import com.lxj.xpopup.R;
import com.lxj.xpopup.animator.PopupAnimator;
import com.lxj.xpopup.animator.TranslateAnimator;
import com.lxj.xpopup.enums.PopupAnimation;
import com.lxj.xpopup.enums.PopupStatus;
import com.lxj.xpopup.util.KeyboardUtils;
import com.lxj.xpopup.util.XPopupUtils;
import com.lxj.xpopup.widget.SmartDragLayout;

import java.util.List;

/**
 * Description: 在底部显示的Popup
 * Create by lxj, at 2018/12/11
 */
public class BottomPopupView extends BasePopupView {
    protected SmartDragLayout bottomPopupContainer;
    public BottomPopupView(@NonNull Context context) {
        super(context);
        bottomPopupContainer = findViewById(R.id.bottomPopupContainer);
    }

    protected void addInnerContent(){
        View contentView = LayoutInflater.from(getContext()).inflate(getImplLayoutId(), bottomPopupContainer, false);
        bottomPopupContainer.addView(contentView);
    }

    @Override
    final protected int getInnerLayoutId() {
        return R.layout._xpopup_bottom_popup_view;
    }

    @Override
    protected void initPopupContent() {
        super.initPopupContent();
        if(bottomPopupContainer.getChildCount()==0){
            addInnerContent();
        }
        bottomPopupContainer.setDuration(getAnimationDuration());
        bottomPopupContainer.enableDrag(popupInfo.enableDrag);
        if(popupInfo.enableDrag) {
            popupInfo.popupAnimation = null;
            getPopupImplView().setTranslationX(popupInfo.offsetX);
            getPopupImplView().setTranslationY(popupInfo.offsetY);
        }else {
            getPopupContentView().setTranslationX(popupInfo.offsetX);
            getPopupContentView().setTranslationY(popupInfo.offsetY);
        }
        bottomPopupContainer.dismissOnTouchOutside(popupInfo.isDismissOnTouchOutside);
        bottomPopupContainer.isThreeDrag(popupInfo.isThreeDrag);

        XPopupUtils.applyPopupSize((ViewGroup) getPopupContentView(), getMaxWidth(), getMaxHeight()
                , getPopupWidth(), getPopupHeight(), null);

        bottomPopupContainer.setOnCloseListener(new SmartDragLayout.OnCloseListener() {
            @Override
            public void onClose() {
                beforeDismiss();
                if(popupInfo!=null && popupInfo.xPopupCallback!=null) popupInfo.xPopupCallback.beforeDismiss(BottomPopupView.this);
                doAfterDismiss();
            }

            @Override
            public void onDrag(int value, float percent, boolean isScrollUp) {
                if(popupInfo==null)return;
                if(popupInfo.xPopupCallback!=null) popupInfo.xPopupCallback.onDrag(BottomPopupView.this, value, percent,isScrollUp);
                if (popupInfo.hasShadowBg && !popupInfo.hasBlurBg) setBackgroundColor(shadowBgAnimator.calculateBgColor(percent));
            }

            @Override
            public void onOpen() { }
        });

        bottomPopupContainer.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if(popupInfo!=null){
                    if(popupInfo.xPopupCallback!=null){
                        popupInfo.xPopupCallback.onClickOutside(BottomPopupView.this);
                    }
                    if(popupInfo.isDismissOnTouchOutside!=null){
                        dismiss();
                    }
                }
            }
        });
    }

    @Override
    protected void doMeasure() {
        super.doMeasure();
        XPopupUtils.applyPopupSize((ViewGroup) getPopupContentView(), getMaxWidth(), getMaxHeight()
                , getPopupWidth(), getPopupHeight(), null);
    }

    private boolean followsIme() {
        return Build.VERSION.SDK_INT >= 30 && popupInfo != null
                && popupInfo.enableDrag && popupInfo.isMoveUpToKeyboard;
    }

    @Override
    protected void showSoftInput(View focusView) {
        if (!followsIme() || getHostWindow() == null) {
            super.showSoftInput(focusView);
            return;
        }
        // 只请求显示一次，避免 show 后紧接着 toggle 打断输入法动画。
        WindowCompat.getInsetsController(getHostWindow(), focusView).show(WindowInsetsCompat.Type.ime());
    }

    @Override
    void registerKeyboardListener() {
        if (!followsIme()) {
            super.registerKeyboardListener();
            return;
        }
        ImeCallback callback = new ImeCallback();
        ViewCompat.setWindowInsetsAnimationCallback(this, callback);
        ViewCompat.setOnApplyWindowInsetsListener(this, (view, insets) -> {
            // 有些系统先发终态 Insets，下一帧才开始动画。无动画时也要校准。
            if (callback.runningIme == null) view.postOnAnimation(callback::syncIfIdle);
            return insets;
        });
        ViewCompat.requestApplyInsets(this);
    }

    @Override
    void checkKeyboardAfterShow() {
        // 入场结束时键盘可能仍在运动，不能再按终态启动一次位移动画。
        if (!followsIme()) super.checkKeyboardAfterShow();
    }

    private final class ImeCallback extends WindowInsetsAnimationCompat.Callback {
        private final int[] location = new int[2];
        private WindowInsetsAnimationCompat runningIme;
        private int lastHeight;

        ImeCallback() {
            super(DISPATCH_MODE_CONTINUE_ON_SUBTREE);
        }

        @Override
        public void onPrepare(@NonNull WindowInsetsAnimationCompat animation) {
            // onStart 之前就会分发终态 Insets，此时应用它会让弹窗闪到终点再跳回来。
            if ((animation.getTypeMask() & WindowInsetsCompat.Type.ime()) != 0) {
                runningIme = animation;
            }
        }

        @NonNull
        @Override
        public WindowInsetsCompat onProgress(@NonNull WindowInsetsCompat insets,
                @NonNull List<WindowInsetsAnimationCompat> runningAnimations) {
            if (runningIme != null) apply(insets);
            return insets;
        }

        @Override
        public void onEnd(@NonNull WindowInsetsAnimationCompat animation) {
            if (animation != runningIme) return;
            runningIme = null;
            postOnAnimation(this::syncIfIdle);
        }

        void syncIfIdle() {
            if (runningIme != null || !isAttachedToWindow()) return;
            WindowInsetsCompat root = ViewCompat.getRootWindowInsets(BottomPopupView.this);
            if (root != null) apply(root);
        }

        private void apply(WindowInsetsCompat insets) {
            int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            // 拖拽以 scrollY 控制露出高度，容器只跟随键盘，不额外插值。
            // 全面屏布局可能延伸到导航栏下方，只减去窗口实际留出的距离。
            getLocationInWindow(location);
            int gap = Math.max(0, getRootView().getHeight() - location[1] - getHeight());
            int overlap = Math.max(0, ime - gap);
            // 展开中途关闭时，系统可能从键盘全高重新开始退场，避免弹窗反向上跳。
            if (popupStatus == PopupStatus.Dismissing) {
                overlap = Math.min(overlap, Math.max(0, Math.round(-bottomPopupContainer.getTranslationY())));
            }
            bottomPopupContainer.setTranslationY(-overlap);
            hasMoveUp = overlap > 0;

            // 保持对外回调的键盘高度不含导航栏。
            int height = Math.max(0, ime - insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom);
            if (height != lastHeight) {
                lastHeight = height;
                notifyKeyboardHeightChanged(height);
            }
        }
    }

    @Override
    public void doShowAnimation() {
        if(popupInfo==null) return;
        if(popupInfo.enableDrag){
            if (popupInfo.hasBlurBg && blurAnimator!=null) {
                blurAnimator.animateShow();
            }
            bottomPopupContainer.open();
        }else {
            super.doShowAnimation();
        }
    }

    @Override
    public void doDismissAnimation() {
        if(popupInfo==null) return;
        if(popupInfo.enableDrag){
            if(popupInfo.hasBlurBg && blurAnimator!=null){
                blurAnimator.animateDismiss();
            }
            bottomPopupContainer.close();
        }else {
            super.doDismissAnimation();
        }
    }

    protected void doAfterDismiss() {
        if(popupInfo==null) return;
        if(popupInfo.enableDrag){
            if (popupInfo.autoOpenSoftInput)
                KeyboardUtils.hideSoftInput(this);
            handler.removeCallbacks(doAfterDismissTask);
            handler.postDelayed(doAfterDismissTask, 0);
        }else {
            super.doAfterDismiss();
        }
    }

    private TranslateAnimator translateAnimator ;
    @Override
    protected PopupAnimator getPopupAnimator() {
        if(popupInfo==null) return null;
        if(translateAnimator==null) translateAnimator = new TranslateAnimator(getPopupContentView(), getAnimationDuration(),
                PopupAnimation.TranslateFromBottom);
        return popupInfo.enableDrag ? null : translateAnimator;
    }

    @Override
    public void dismiss() {
        if(popupInfo==null) return;
        if(popupInfo.enableDrag){
            if (popupStatus == PopupStatus.Dismissing) return;
            popupStatus = PopupStatus.Dismissing;
            handler.removeCallbacks(doAfterShowTask);
            if (popupInfo.autoOpenSoftInput) KeyboardUtils.hideSoftInput(this);
            clearFocus();
            bottomPopupContainer.close();
        }else {
            super.dismiss();
        }
    }

    /**
     * 具体实现的类的布局
     *
     * @return
     */
    protected int getImplLayoutId() {
        return 0;
    }

    @Override
    protected void onDetachedFromWindow() {
        if(popupInfo!=null && !popupInfo.enableDrag && translateAnimator!=null){
            getPopupContentView().setTranslationX(translateAnimator.startTranslationX);
            getPopupContentView().setTranslationY(translateAnimator.startTranslationY);
            translateAnimator.hasInit = true;
        }
        super.onDetachedFromWindow();
    }
}
