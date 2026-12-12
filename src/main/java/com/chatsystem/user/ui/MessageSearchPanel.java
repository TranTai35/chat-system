package com.chatsystem.user.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.Theme;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.ConversationSummary;
import com.chatsystem.model.MessageSearchResult;
import com.chatsystem.service.ChatService;
import com.chatsystem.service.Services;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Người dùng. Tìm chuỗi trong lịch sử chat với tất cả mọi người.
 * - Ô từ khoá (tìm khi ngừng gõ), chọn phạm vi "Trong:" 1 hội thoại hoặc tất cả
 * - Kết quả: hội thoại, người gửi, nội dung (tô vàng từ khoá), thời gian; sắp xếp mới nhất / cũ nhất
 * - Bấm đúp 1 dòng hoặc nút "Mở đoạn chat": mở khung chat, cuộn tới đúng tin đó
 * Dữ liệu: {@link ChatService#searchMessages} tìm trên máy chủ, không phân biệt hoa thường và dấu,
 * bỏ tin đã xoá phía mình, tin trước mốc xoá lịch sử và nhóm mã hoá (máy chủ chỉ có bản mã).
 */
public class MessageSearchPanel extends BaseTablePanel {

    // Thứ tự cột
    public static final int COL_CONVERSATION = 0;
    public static final int COL_SENDER = 1;
    public static final int COL_CONTENT = 2;
    public static final int COL_TIME = 3;

    /** Gõ xong bao lâu thì tìm (ms), để không gọi máy chủ ở từng chữ. */
    public static final int TYPING_DELAY_MS = 350;
    /** Số ký tự tối đa hiện ở cột nội dung; dài hơn thì cắt quanh từ khoá. */
    private static final int SNIPPET_LENGTH = 60;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final ChatService chatService = Services.chat();
    private final JComboBox<Scope> scopeFilter;
    private final JButton openButton;
    private final JLabel statusLabel = UiUtil.muted(" ");
    private final Timer typingTimer;
    private Consumer<MessageSearchResult> openChatHandler;

    /** Kết quả của lần tìm gần nhất (mọi hội thoại). */
    private List<MessageSearchResult> results = List.of();
    /** Kết quả đang hiện trên bảng, theo chỉ số dòng trong model. */
    private final List<MessageSearchResult> shown = new ArrayList<>();
    /** Từ khoá của lần tìm gần nhất (tô sáng theo từ này, không theo chữ đang gõ dở). */
    private String searchedKeyword = "";
    /** Số thứ tự lần tìm, bỏ kết quả của lần tìm cũ về muộn. */
    private int searchSeq;

    public MessageSearchPanel() {
        super("Tìm trong tin nhắn", new String[]{"Hội thoại", "Người gửi", "Nội dung", "Thời gian"});

        // ----- Bộ lọc: ô tìm kiếm chính là ô từ khoá; máy chủ tìm nên tắt lọc ở bảng -----
        setSearchPlaceholder("Nhập từ khoá (không cần dấu)");
        setLocalSearchEnabled(false);
        scopeFilter = addFilter("Trong:", new JComboBox<>());
        scopeFilter.addItem(Scope.ALL);

        // ----- Sắp xếp -----
        addSortOption("Mới nhất", COL_TIME, SortOrder.DESCENDING);
        addSortOption("Cũ nhất", COL_TIME, SortOrder.ASCENDING);

        // ----- Nút thao tác -----
        openButton = addAction(UiUtil.primaryButton("Mở đoạn chat"));

        getTable().getColumnModel().getColumn(COL_CONTENT).setCellRenderer(new KeywordRenderer());
        getTable().setToolTipText("Bấm đúp 1 dòng để mở khung chat và nhảy đến tin nhắn đó");
        setColumnWidth(COL_CONVERSATION, 180);
        setColumnWidth(COL_SENDER, 140);
        setColumnWidth(COL_CONTENT, 460);
        setColumnWidth(COL_TIME, 140);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(Theme.GAP, 0, 0, 0));
        addFilter(null, statusLabel);

        getTable().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    openSelected();
                }
            }
        });
        openButton.addActionListener(e -> openSelected());

        typingTimer = new Timer(TYPING_DELAY_MS, e -> search());
        typingTimer.setRepeats(false);
        getSearchField().getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { typingTimer.restart(); }
            public void removeUpdate(DocumentEvent e) { typingTimer.restart(); }
            public void changedUpdate(DocumentEvent e) { typingTimer.restart(); }
        });
        getSearchField().addActionListener(e -> {   // Enter: tìm ngay
            typingTimer.stop();
            search();
        });
        scopeFilter.addActionListener(e -> showResults());

        // Mỗi lần mở màn: tải lại danh sách hội thoại cho ô "Trong:", tìm lại nếu đã có từ khoá
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                reloadScopes();
                if (!getSearchField().getText().isBlank()) {
                    search();
                }
            }
        });
        reloadScopes();
    }

    /**
     * Việc cần làm khi mở 1 kết quả (UserMainFrame chuyển sang màn "Tin nhắn", mở cuộc chat và nhảy tới tin).
     * Từ khoá đang tìm lấy bằng {@link #getKeyword()}.
     */
    public void setOpenChatHandler(Consumer<MessageSearchResult> handler) {
        this.openChatHandler = handler;
    }

    /** Từ khoá của lần tìm gần nhất. */
    public String getKeyword() {
        return searchedKeyword;
    }

    private void openSelected() {
        int row = getSelectedModelRow();
        if (row < 0 || row >= shown.size() || openChatHandler == null) {
            return;
        }
        openChatHandler.accept(shown.get(row));
    }

    /** Gọi máy chủ tìm theo từ khoá trong ô (luồng nền). */
    public void search() {
        if (!Session.isLoggedIn()) {
            return;
        }
        String keyword = getSearchField().getText().strip();
        int seq = ++searchSeq;
        if (keyword.isEmpty()) {
            searchedKeyword = "";
            results = List.of();
            showResults();
            statusLabel.setText(" ");
            return;
        }
        if (keyword.length() > ChatService.MAX_KEYWORD_LENGTH) {
            statusLabel.setText("Từ khoá dài quá " + ChatService.MAX_KEYWORD_LENGTH + " ký tự.");
            return;
        }
        statusLabel.setText("Đang tìm...");
        Async.run(() -> chatService.searchMessages(keyword), list -> {
            if (seq != searchSeq) {
                return;   // đã gõ từ khác, có lần tìm mới hơn
            }
            searchedKeyword = keyword;
            results = list;
            showResults();
        }, err -> {
            if (seq == searchSeq) {
                statusLabel.setText(err.getMessage());
            }
        });
    }

    /** Điền bảng theo kết quả và phạm vi "Trong:" đang chọn. */
    private void showResults() {
        Scope scope = (Scope) scopeFilter.getSelectedItem();
        int me = Session.isLoggedIn() ? Session.currentUserId() : -1;
        shown.clear();
        List<Object[]> rows = new ArrayList<>();
        for (MessageSearchResult r : results) {
            if (scope != null && scope.id() != null && scope.id() != r.getConversationId()) {
                continue;
            }
            shown.add(r);
            String sender = Objects.equals(r.getSenderId(), me) ? "Bạn"
                    : r.getSenderName() != null ? r.getSenderName() : "Người dùng đã bị xoá";
            rows.add(new Object[]{r.getConversationTitle(), sender, r.getContent(),
                    r.getSentAt() == null ? "" : r.getSentAt().format(TIME)});
        }
        setRows(rows);
        getTable().repaint();
        if (!searchedKeyword.isEmpty()) {
            String more = results.size() >= ChatService.SEARCH_LIMIT
                    ? " (hiển thị " + ChatService.SEARCH_LIMIT + " tin mới nhất)" : "";
            statusLabel.setText(shown.isEmpty() ? "Không tìm thấy tin nhắn nào."
                    : "Tìm thấy " + shown.size() + " tin nhắn" + more + ". Nhóm mã hoá không tìm ở đây được.");
        }
    }

    /** Ô "Trong:": tất cả, hoặc 1 hội thoại không mã hoá của mình. */
    private void reloadScopes() {
        if (!Session.isLoggedIn()) {
            return;
        }
        Async.run(chatService::listConversations, list -> {
            Scope selected = (Scope) scopeFilter.getSelectedItem();
            ActionListenerGuard guard = new ActionListenerGuard(scopeFilter);
            scopeFilter.removeAllItems();
            scopeFilter.addItem(Scope.ALL);
            Scope keep = Scope.ALL;
            for (ConversationSummary c : list) {
                if (c.isEncrypted()) {
                    continue;
                }
                Scope s = new Scope(c.getId(), c.getTitle());
                scopeFilter.addItem(s);
                if (selected != null && Objects.equals(selected.id(), s.id())) {
                    keep = s;
                }
            }
            scopeFilter.setSelectedItem(keep);
            guard.restore();
            showResults();
        }, err -> { });
    }

    // Getter để gắn sự kiện / chạy thử
    public JComboBox<Scope> getScopeFilter() { return scopeFilter; }
    public JButton getOpenButton() { return openButton; }
    public JLabel getStatusLabel() { return statusLabel; }
    /** Kết quả đang hiện trên bảng, theo thứ tự dòng trong model. */
    public List<MessageSearchResult> getShownResults() { return List.copyOf(shown); }

    /** 1 lựa chọn của ô "Trong:"; {@code id == null} là tất cả hội thoại. */
    public record Scope(Integer id, String title) {
        static final Scope ALL = new Scope(null, "Tất cả hội thoại");

        @Override
        public String toString() {
            return title;
        }
    }

    /** Tạm gỡ sự kiện của combobox khi điền lại, để không tìm lại nhiều lần. */
    private static final class ActionListenerGuard {
        private final JComboBox<?> box;
        private final java.awt.event.ActionListener[] listeners;

        ActionListenerGuard(JComboBox<?> box) {
            this.box = box;
            this.listeners = box.getActionListeners();
            for (java.awt.event.ActionListener l : listeners) {
                box.removeActionListener(l);
            }
        }

        void restore() {
            for (java.awt.event.ActionListener l : listeners) {
                box.addActionListener(l);
            }
        }
    }

    /** Cột nội dung: tô nền Theme.HIGHLIGHT các chỗ khớp từ khoá (không phân biệt hoa thường và dấu). */
    private class KeywordRenderer extends DefaultTableCellRenderer {
        private final String highlightHex = hex(Theme.HIGHLIGHT);
        private final String textHex = hex(Theme.TEXT);

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            String text = value == null ? "" : value.toString();
            String keyword = searchedKeyword;
            super.getTableCellRendererComponent(table, highlight(snippet(text, keyword), keyword),
                    selected, focused, row, column);
            setToolTipText(text);   // rê chuột để xem đủ nội dung
            return this;
        }

        /** Tin dài: chỉ hiện đoạn quanh chỗ khớp đầu tiên, "…" ở chỗ bị cắt (giống wireframe). */
        private String snippet(String text, String keyword) {
            if (text.length() <= SNIPPET_LENGTH) {
                return text;
            }
            int hit = TextFold.indexOf(text, keyword, 0);
            int start = hit < 0 ? 0 : Math.max(0, hit - SNIPPET_LENGTH / 3);
            int end = Math.min(text.length(), start + SNIPPET_LENGTH);
            return (start > 0 ? "…" : "") + text.substring(start, end).trim() + (end < text.length() ? "…" : "");
        }

        private String highlight(String text, String keyword) {
            if (keyword.isEmpty()) {
                return text;
            }
            String folded = TextFold.fold(text);
            String needle = TextFold.fold(keyword);
            StringBuilder html = new StringBuilder("<html><nobr>");   // nobr: giữ 1 dòng, dài thì xem tooltip
            int from = 0;
            for (int i = folded.indexOf(needle); i >= 0; i = folded.indexOf(needle, from)) {
                html.append(escape(text.substring(from, i)))
                        .append("<span style='background:").append(highlightHex).append(";color:").append(textHex).append("'>")
                        .append(escape(text.substring(i, i + needle.length())))
                        .append("</span>");
                from = i + needle.length();
            }
            return html.append(escape(text.substring(from))).append("</nobr></html>").toString();
        }

        private static String hex(Color c) {
            return String.format("#%06X", c.getRGB() & 0xFFFFFF);
        }

        /** Thoát ký tự HTML; dấu cách thành &amp;nbsp; để không bị nuốt ngay trước / sau chỗ tô sáng. */
        private String escape(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace(" ", "&nbsp;");
        }
    }
}
