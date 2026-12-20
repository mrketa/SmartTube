package com.liskovsoft.smartyoutubetv2.tv.presenter;

import androidx.leanback.widget.ListRowPresenter;
import androidx.leanback.widget.Presenter;
import androidx.leanback.widget.RowHeaderPresenter;
import com.liskovsoft.smartyoutubetv2.tv.util.ViewUtil;

public class CustomListRowPresenter extends ListRowPresenter {
    public CustomListRowPresenter() {
        super(ViewUtil.FOCUS_ZOOM_FACTOR, ViewUtil.FOCUS_DIMMER_ENABLED);
        setSelectEffectEnabled(ViewUtil.ROW_SELECT_EFFECT_ENABLED);
        setShadowEnabled(false);
        setHeaderPresenter(new RowHeaderPresenter() {
            @Override
            public void onBindViewHolder(Presenter.ViewHolder viewHolder, Object item) {
                super.onBindViewHolder(viewHolder, item);
                viewHolder.view.setAlpha(0.85f);
            }

            @Override
            protected void onSelectLevelChanged(RowHeaderPresenter.ViewHolder holder) {
                holder.view.setAlpha(0.85f + holder.getSelectLevel() * 0.15f);
            }
        });
    }
}
