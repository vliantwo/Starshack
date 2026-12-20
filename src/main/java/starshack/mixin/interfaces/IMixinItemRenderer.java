package starshack.mixin.interfaces;

public interface IMixinItemRenderer {
    void setCancelUpdate(boolean cancel);

    void setCancelReset(boolean reset);

    float getEquippedProgress();

    boolean isRenderItemInUse();

    void setRenderItemInUse(boolean renderItemInUse);
}
