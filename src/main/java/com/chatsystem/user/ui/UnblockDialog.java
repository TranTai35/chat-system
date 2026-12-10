package com.chatsystem.user.ui;

import com.chatsystem.common.ui.BaseDialog;

import javax.swing.*;
import java.awt.*;

/** Dialog xác nhận bỏ chặn. Bấm "Bỏ chặn" thì {@link #isConfirmed()} trả về true. */
public class UnblockDialog extends BaseDialog {

    private boolean confirmed;

    public UnblockDialog(Window owner, String username, String fullName) {
        super(owner, "Bỏ chặn", null);
        JLabel text = new JLabel("<html><body style='width: 360px'>Bỏ chặn <b>" + username
                + "</b> (" + fullName + ")? Người này sẽ nhắn tin và gửi lời mời kết bạn cho bạn được.</body></html>");
        setContent(text);
        setPrimaryText("Bỏ chặn");
        getPrimaryButton().addActionListener(e -> {
            confirmed = true;
            dispose();
        });
        finish();
    }

    public boolean isConfirmed() { return confirmed; }
}
