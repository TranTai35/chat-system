package com.chatsystem.user.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.crypto.GroupCrypto;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.Theme;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.ConversationSummary;
import com.chatsystem.net.PushEvent;
import com.chatsystem.service.ChatService;
import com.chatsystem.service.FriendService;
import com.chatsystem.service.Services;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Người dùng. Màn "Tin nhắn": danh sách hội thoại bên trái + khung chat bên phải.
 * Dùng chung cho chat riêng và chat nhóm (xem docs/DESIGN.md mục 5.4).
 * <ul>
 *   <li>Trái (300px): tìm hội thoại, danh sách hội thoại (chấm online / biểu tượng nhóm / ổ khoá nhóm mã hoá,
 *       tin cuối, giờ, số tin chưa đọc), nút + Tạo nhóm</li>
 *   <li>Header: tên, trạng thái hoặc "Đã mã hoá" + số thành viên, nút tìm trong cuộc chat, menu ⋮
 *       (Xoá toàn bộ lịch sử, Báo cáo spam, Chặn với chat riêng / Quản lý nhóm với chat nhóm)</li>
 *   <li>Thanh tìm trong cuộc chat: tô vàng kết quả</li>
 *   <li>Tin nhắn chia theo ngày; bong bóng của mình bên phải (xanh), người khác bên trái (xám);
 *       chuột phải 1 tin -> "Xoá tin nhắn" (phía mình). Ctrl + bấm để chọn nhiều tin rồi xoá 1 lần.</li>
 *   <li>Ô nhập: nút Gợi ý và Chỉnh câu (LLM), ô nhập tin (Enter để gửi), nút Gửi</li>
 * </ul>
 * Nhóm mã hoá: gửi bằng {@link GroupCrypto#sendEncrypted}, hiện tin bằng {@link GroupCrypto#textOf}
 * (giải mã ở máy mình, chạy nền vì có thể phải tải khoá nhóm).
 * Dữ liệu qua {@link ChatService}. Tin mới: chạy {@code mode=remote} thì máy chủ đẩy
 * {@code PushEvent.NEW_MESSAGE} xuống và tin hiện ngay; chạy {@code mode=local} thì hỏi mỗi giây (dự phòng).
 */
public class ChatPanel extends JPanel {

    public static final int LIST_WIDTH = 300;
    public static final int HEADER_HEIGHT = 56;
    /** Bong bóng tin nhắn rộng tối đa 60% khung chat. */
    public static final double BUBBLE_MAX_RATIO = 0.6;
    /** mode=local: hỏi tin mới mỗi giây. */
    public static final int POLL_MS = 1000;
    /**
     * Làm mới danh sách hội thoại (chấm online, tin cuối, số chưa đọc) định kỳ. mode=remote có kênh đẩy báo tin mới
     * nên chỉ cần thưa; mode=local không có kênh đẩy nên làm mới dày hơn.
     */
    public static final int LIST_REFRESH_REMOTE_MS = 15_000;
    public static final int LIST_REFRESH_LOCAL_MS = 3_000;

    private static final int ICON_SIZE = 16;
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter SHORT_DAY = DateTimeFormatter.ofPattern("dd/MM");

    private final ChatService chatService = Services.chat();
    private final FriendService friendService = Services.friend();

    // ----- Cột trái: danh sách hội thoại -----
    private final JTextField conversationSearchField = UiUtil.textField("Tìm hội thoại", 20);
    private final DefaultListModel<ConversationSummary> conversationModel = new DefaultListModel<>();
    private final JList<ConversationSummary> conversationList = new JList<>(conversationModel);
    private final JButton createGroupButton = UiUtil.button("+ Tạo nhóm");

    // ----- Header cuộc chat -----
    private final JLabel nameLabel = UiUtil.heading("");
    private final JLabel statusLabel = new JLabel();
    private final JLabel membersLabel = UiUtil.muted("");
    private final JButton searchButton = iconButton(ChatIcons.search(ICON_SIZE, Theme.TEXT), "Tìm trong cuộc chat");
    private final JButton moreButton = iconButton(ChatIcons.more(ICON_SIZE, Theme.TEXT), "Tuỳ chọn");

    // ----- Thanh tìm trong cuộc chat -----
    private final JPanel searchBar = new JPanel(new BorderLayout(Theme.GAP, 0));
    private final JTextField searchField = UiUtil.textField("Tìm trong cuộc chat", 20);
    private final JLabel searchCountLabel = UiUtil.muted("");
    private final JButton prevResultButton = UiUtil.button("↑");
    private final JButton nextResultButton = UiUtil.button("↓");
    private final JButton closeSearchButton = UiUtil.button("×");

    // ----- Tin nhắn -----
    private final MessageListPanel messageList = new MessageListPanel();
    private final JScrollPane messageScroll = new JScrollPane(messageList);

    // ----- Ô nhập -----
    private final JButton suggestButton = UiUtil.button("Gợi ý");
    private final JButton polishButton = UiUtil.button("Chỉnh câu");
    private final JPopupMenu suggestMenu = new JPopupMenu();
    private final JTextField messageField = UiUtil.textField("Nhập tin nhắn...", 30);
    private final JButton sendButton = UiUtil.primaryButton("Gửi");

    // ----- Thanh chọn nhiều tin -----
    private final JPanel selectionBar = new JPanel(new BorderLayout(Theme.GAP, 0));
    private final JLabel selectionLabel = new JLabel();
    private final JButton deleteSelectedButton = UiUtil.button("Xoá các tin đã chọn");
    private final JButton clearSelectionButton = UiUtil.button("Bỏ chọn");

    // ----- Menu -----
    private final JPopupMenu messageMenu = new JPopupMenu();
    private final JMenuItem deleteMessageItem = dangerItem("Xoá tin nhắn");
    private final JPopupMenu moreMenu = new JPopupMenu();
    private final JMenuItem clearHistoryItem = dangerItem("Xoá toàn bộ lịch sử");
    private final JMenuItem reportSpamItem = dangerItem("Báo cáo spam");
    private final JMenuItem blockItem = dangerItem("Chặn");
    private final JMenuItem manageGroupItem = new JMenuItem("Quản lý nhóm");

    // ----- Trạng thái -----
    /** Mọi hội thoại vừa tải; {@link #conversationModel} là phần khớp ô tìm hội thoại. */
    private List<ConversationSummary> conversations = new ArrayList<>();
    /** Cuộc chat đang mở (null nếu chưa chọn). */
    private ConversationSummary current;
    /** Tin của cuộc chat đang mở, theo thứ tự id. */
    private final List<com.chatsystem.model.Message> messages = new ArrayList<>();
    private long lastMessageId;
    /** Đang hỏi tin mới (mode=local), tránh chồng 2 lượt hỏi. */
    private boolean polling;
    /** Hội thoại cần chọn sau lần tải danh sách tới (mở từ màn khác). */
    private Integer pendingSelectId;
    private String pendingSelectTitle;
    private String pendingKeyword;
    /** Đang tự đổi lựa chọn trong danh sách (sau khi tải lại), không mở lại cuộc chat. */
    private boolean adjustingSelection;
    /** Tin cần nhảy tới sau lần tải danh sách tới (bấm 1 kết quả ở màn "Tìm trong tin nhắn"). */
    private long pendingJumpId;
    /** Tin cần cuộn tới ở lần vẽ khung chat tới, và được viền để dễ thấy; 0 nếu không có. */
    private long jumpToMessageId;
    /** Tin đang chọn (Ctrl + bấm) để xoá nhiều tin 1 lần. */
    private final Set<Long> selectedIds = new LinkedHashSet<>();
    /** Nội dung hiện của tin mã hoá đã giải mã ở máy mình (id tin -> bản rõ hoặc {@link GroupCrypto#UNREADABLE}). */
    private final Map<Long, String> decrypted = new HashMap<>();
    /** Các bong bóng khớp ô tìm trong cuộc chat và vị trí đang xem (nút ↑ ↓). */
    private List<Bubble> matches = List.of();
    private int matchIndex;

    public ChatPanel() {
        super(new BorderLayout());
        setBackground(Theme.SURFACE);

        messageMenu.add(deleteMessageItem);

        add(buildConversationPane(), BorderLayout.WEST);
        add(buildChatPane(), BorderLayout.CENTER);

        conversationList.addListSelectionListener(e -> {
            ConversationSummary c = conversationList.getSelectedValue();
            if (!e.getValueIsAdjusting() && !adjustingSelection && c != null
                    && (current == null || current.getId() != c.getId())) {
                openConversation(c);
            }
        });
        conversationSearchField.getDocument().addDocumentListener(onChange(this::applyConversationFilter));
        searchButton.addActionListener(e -> setSearchVisible(!searchBar.isVisible()));
        closeSearchButton.addActionListener(e -> setSearchVisible(false));
        moreButton.addActionListener(e -> moreMenu.show(moreButton, 0, moreButton.getHeight()));
        searchField.getDocument().addDocumentListener(onChange(this::applySearch));

        prevResultButton.addActionListener(e -> showMatch(matchIndex - 1));
        nextResultButton.addActionListener(e -> showMatch(matchIndex + 1));
        searchField.addActionListener(e -> showMatch(matchIndex + 1));   // Enter: kết quả kế tiếp

        sendButton.addActionListener(e -> sendMessage());
        messageField.addActionListener(e -> sendMessage());   // Enter để gửi
        suggestButton.addActionListener(e -> showSuggestions());
        polishButton.addActionListener(e -> polishDraft());
        deleteSelectedButton.addActionListener(e -> deleteSelected());
        clearSelectionButton.addActionListener(e -> clearSelection());
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clearSelection");
        getActionMap().put("clearSelection", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                clearSelection();
            }
        });
        deleteMessageItem.addActionListener(e -> deleteMessage());
        clearHistoryItem.addActionListener(e -> clearHistory());
        reportSpamItem.addActionListener(e -> reportSpam());
        blockItem.addActionListener(e -> blockOther());

        // Nhóm: dialog của Khang (tạo / quản lý nhóm)
        createGroupButton.addActionListener(e -> {
            CreateGroupDialog dialog = new CreateGroupDialog(owner());
            dialog.setOnCreated(group -> reloadConversations());
            dialog.setVisible(true);
        });
        manageGroupItem.addActionListener(e -> {
            if (current != null && current.isGroup()) {
                ManageGroupDialog dialog = new ManageGroupDialog(owner(), current.getId(), current.getTitle(),
                        current.isEncrypted());
                dialog.setVisible(true);   // hộp thoại chặn đến khi đóng
                if (dialog.hasLeft()) {
                    showEmptyChat();
                }
                reloadConversations();
            }
        });

        // Tin mới máy chủ đẩy xuống (mode=remote). Hàm nghe chạy ở luồng socket -> cập nhật giao diện qua EDT.
        Services.addPushListener(event -> {
            if (PushEvent.NEW_MESSAGE.equals(event.type())
                    && event.payload() instanceof com.chatsystem.model.Message m) {
                SwingUtilities.invokeLater(() -> onIncomingMessage(m));
            } else if (PushEvent.PRESENCE_CHANGED.equals(event.type())
                    || PushEvent.GROUP_CHANGED.equals(event.type())) {
                SwingUtilities.invokeLater(this::reloadConversations);
            } else if (PushEvent.GROUP_REMOVED.equals(event.type())) {
                // Mình bị xoá khỏi nhóm: nếu đang mở nhóm đó thì đóng khung chat
                SwingUtilities.invokeLater(() -> {
                    if (event.payload() instanceof Integer id) {
                        GroupCrypto.forget(id);   // bỏ khoá nhóm đã nhớ
                        if (current != null && current.isGroup() && id == current.getId()) {
                            showEmptyChat();
                        }
                    }
                    reloadConversations();
                });
            }
        });
        // mode=local: không có kênh đẩy, hỏi tin mới mỗi giây
        if (!Services.isRemote()) {
            new Timer(POLL_MS, e -> pollNewMessages()).start();
        }
        new Timer(Services.isRemote() ? LIST_REFRESH_REMOTE_MS : LIST_REFRESH_LOCAL_MS, e -> {
            if (isShowing()) {
                reloadConversations();
            }
        }).start();
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                reloadConversations();
            }
        });

        showEmptyChat();
        reloadConversations();
    }

    // ================= Dựng giao diện =================

    private JComponent buildConversationPane() {
        JPanel pane = new JPanel(new BorderLayout());
        pane.setBackground(Theme.SURFACE);
        pane.setPreferredSize(new Dimension(LIST_WIDTH, 0));
        pane.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.BORDER));

        conversationSearchField.putClientProperty("JTextField.showClearButton", true);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(UiUtil.padding(Theme.GAP + 4));
        top.add(conversationSearchField);

        conversationList.setCellRenderer(new ConversationRenderer());
        conversationList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        conversationList.setBackground(Theme.SURFACE);
        JScrollPane scroll = new JScrollPane(conversationList);
        scroll.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, Theme.BORDER));

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        bottom.setBorder(UiUtil.padding(Theme.GAP + 4));
        bottom.add(createGroupButton);

        pane.add(top, BorderLayout.NORTH);
        pane.add(scroll, BorderLayout.CENTER);
        pane.add(bottom, BorderLayout.SOUTH);
        return pane;
    }

    private JComponent buildChatPane() {
        JPanel pane = new JPanel(new BorderLayout());
        pane.setBackground(Theme.SURFACE);

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(buildHeader(), BorderLayout.NORTH);
        north.add(buildSearchBar(), BorderLayout.SOUTH);

        messageScroll.setBorder(BorderFactory.createEmptyBorder());
        messageScroll.getViewport().setBackground(Theme.SURFACE);
        messageScroll.getVerticalScrollBar().setUnitIncrement(Theme.PADDING);
        messageScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        pane.add(north, BorderLayout.NORTH);
        pane.add(messageScroll, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        south.add(buildSelectionBar(), BorderLayout.NORTH);
        south.add(buildInputBar(), BorderLayout.SOUTH);
        pane.add(south, BorderLayout.SOUTH);
        return pane;
    }

    private JComponent buildHeader() {
        JPanel header = new JPanel(new BorderLayout(Theme.GAP, 0));
        header.setBackground(Theme.SURFACE);
        header.setPreferredSize(new Dimension(0, HEADER_HEIGHT));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
                BorderFactory.createEmptyBorder(0, Theme.PADDING + 4, 0, Theme.PADDING)));

        statusLabel.setFont(Theme.FONT_SMALL);
        statusLabel.setIconTextGap(4);

        header.add(centeredRow(nameLabel, statusLabel, membersLabel), BorderLayout.WEST);
        header.add(centeredRow(searchButton, moreButton), BorderLayout.EAST);
        return header;
    }

    private JComponent buildSearchBar() {
        searchBar.setBackground(Theme.BACKGROUND);
        searchBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
                BorderFactory.createEmptyBorder(Theme.GAP, Theme.PADDING + 4, Theme.GAP, Theme.PADDING)));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, Theme.GAP, 0));
        buttons.setOpaque(false);
        buttons.add(searchCountLabel);
        buttons.add(prevResultButton);
        buttons.add(nextResultButton);
        buttons.add(closeSearchButton);
        prevResultButton.setToolTipText("Kết quả trước");
        nextResultButton.setToolTipText("Kết quả sau");
        closeSearchButton.setToolTipText("Đóng");

        searchBar.add(searchField, BorderLayout.CENTER);
        searchBar.add(buttons, BorderLayout.EAST);
        searchBar.setVisible(false);
        return searchBar;
    }

    private JComponent buildInputBar() {
        JPanel bar = new JPanel(new BorderLayout(Theme.GAP, 0));
        bar.setBackground(Theme.SURFACE);
        bar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER),
                BorderFactory.createEmptyBorder(Theme.GAP + 4, Theme.PADDING + 4, Theme.GAP + 4, Theme.PADDING)));

        suggestButton.setIcon(ChatIcons.sparkle(ICON_SIZE, Theme.PRIMARY));
        suggestButton.setToolTipText(SUGGEST_TIP);
        polishButton.setToolTipText(POLISH_TIP);

        JPanel llm = new JPanel(new FlowLayout(FlowLayout.LEFT, Theme.GAP, 0));
        llm.setOpaque(false);
        llm.add(suggestButton);
        llm.add(polishButton);

        bar.add(llm, BorderLayout.WEST);
        bar.add(messageField, BorderLayout.CENTER);
        bar.add(sendButton, BorderLayout.EAST);
        return bar;
    }

    private static final String SUGGEST_TIP = "Nhờ LLM gợi ý câu trả lời theo các tin gần đây, bấm 1 gợi ý để điền vào ô nhập";
    private static final String POLISH_TIP = "Nhờ LLM chỉnh câu đang gõ cho gọn và lịch sự, rồi bạn xem lại và tự bấm Gửi";
    private static final String NO_LLM_ENCRYPTED =
            "Nhóm mã hoá: không gửi nội dung tin cho máy chủ và LLM, nên không dùng được Gợi ý / Chỉnh câu";

    /** Thanh hiện khi đang chọn nhiều tin: "Đã chọn n tin  [Xoá n tin] [Bỏ chọn]". */
    private JComponent buildSelectionBar() {
        selectionBar.setBackground(Theme.BACKGROUND);
        selectionBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, Theme.BORDER),
                BorderFactory.createEmptyBorder(Theme.GAP, Theme.PADDING + 4, Theme.GAP, Theme.PADDING)));
        deleteSelectedButton.setForeground(Theme.DANGER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, Theme.GAP, 0));
        buttons.setOpaque(false);
        buttons.add(deleteSelectedButton);
        buttons.add(clearSelectionButton);
        selectionBar.add(selectionLabel, BorderLayout.CENTER);
        selectionBar.add(buttons, BorderLayout.EAST);
        selectionBar.setVisible(false);
        return selectionBar;
    }

    // ================= Danh sách hội thoại =================

    /** Tải lại danh sách hội thoại (luồng nền), giữ cuộc chat đang mở. */
    public void reloadConversations() {
        if (!Session.isLoggedIn()) {
            return;
        }
        Async.run(chatService::listConversations, this::showConversations, err -> { });
    }

    private void showConversations(List<ConversationSummary> list) {
        conversations = list;
        if (current != null) {
            ConversationSummary still = null;
            for (ConversationSummary c : list) {
                if (c.getId() == current.getId()) {
                    still = c;
                    break;
                }
            }
            if (still == null) {
                showEmptyChat();   // đã rời / bị xoá khỏi nhóm, hoặc nhóm bị xoá
            } else {
                current = still;   // cập nhật tên nhóm, chấm online, số thành viên trên header
                updateHeader();
            }
        }
        applyConversationFilter();

        // Mở hội thoại đang chờ (bấm "Nhắn tin" ở màn khác, hoặc kết quả tìm tin nhắn)
        ConversationSummary target = null;
        for (ConversationSummary c : list) {
            if ((pendingSelectId != null && c.getId() == pendingSelectId)
                    || (pendingSelectTitle != null && c.getTitle().equals(pendingSelectTitle))) {
                target = c;
                break;
            }
        }
        if (target != null) {
            pendingSelectId = null;
            pendingSelectTitle = null;
            conversationSearchField.setText("");
            if (pendingKeyword != null && !pendingKeyword.isEmpty()) {
                searchField.setText(pendingKeyword);
                searchBar.setVisible(true);
                jumpToMatch = true;
            }
            pendingKeyword = null;
            jumpToMessageId = pendingJumpId;
            pendingJumpId = 0;
            if (current != null && current.getId() == target.getId()) {
                applySearch();
                scrollToBottom();
            } else {
                openConversation(target);
            }
            selectInList(target.getId());
            messageField.requestFocusInWindow();
        }
    }

    /** Lọc danh sách theo ô "Tìm hội thoại" (không phân biệt hoa thường, có dấu hay không dấu). */
    private void applyConversationFilter() {
        String q = TextFold.fold(conversationSearchField.getText().trim());
        adjustingSelection = true;
        try {
            conversationModel.clear();
            for (ConversationSummary c : conversations) {
                if (q.isEmpty() || TextFold.fold(c.getTitle()).contains(q)
                        || (c.getOtherUsername() != null && TextFold.fold(c.getOtherUsername()).contains(q))) {
                    conversationModel.addElement(c);
                }
            }
            if (current != null) {
                selectInList(current.getId());
            }
        } finally {
            adjustingSelection = false;
        }
    }

    private void selectInList(int conversationId) {
        boolean old = adjustingSelection;
        adjustingSelection = true;
        try {
            for (int i = 0; i < conversationModel.size(); i++) {
                if (conversationModel.get(i).getId() == conversationId) {
                    conversationList.setSelectedIndex(i);
                    conversationList.ensureIndexIsVisible(i);
                    return;
                }
            }
            conversationList.clearSelection();
        } finally {
            adjustingSelection = old;
        }
    }

    /**
     * Mở chat riêng với 1 người (bấm "Nhắn tin" ở màn Bạn bè đang online, Tìm người).
     * Hai người chưa chat lần nào thì tạo cuộc chat mới trong CSDL.
     */
    public void openPrivateChat(int userId) {
        Async.run(() -> chatService.openPrivateConversation(userId), id -> {
            pendingSelectId = id;
            reloadConversations();
        });
    }

    /**
     * Mở 1 hội thoại theo tên, bật thanh tìm với từ khoá và cuộn tới tin khớp đầu tiên.
     * Dùng khi bấm 1 kết quả ở màn "Tìm trong tin nhắn".
     */
    public void openConversation(String name, String keyword) {
        pendingSelectTitle = name;
        pendingKeyword = keyword;
        reloadConversations();
    }

    /**
     * Mở cuộc chat {@code conversationId}, cuộn tới tin {@code messageId} (viền cam) và tô từ khoá.
     * Dùng khi bấm 1 kết quả ở màn "Tìm trong tin nhắn".
     */
    public void openMessage(int conversationId, long messageId, String keyword) {
        pendingSelectId = conversationId;
        pendingJumpId = messageId;
        pendingKeyword = keyword;
        reloadConversations();
    }

    // ================= Cuộc chat đang mở =================

    /** Mở 1 cuộc chat: đổi header, menu ⋮, tải lịch sử và đánh dấu đã đọc. */
    private void openConversation(ConversationSummary c) {
        current = c;
        messages.clear();
        decrypted.clear();
        selectedIds.clear();
        updateSelectionBar();
        lastMessageId = 0;
        setInputEnabled(true);
        updateHeader();   // sau setInputEnabled: nhóm mã hoá thì tắt Gợi ý / Chỉnh câu
        messageList.setLines(List.of(), false);

        int convId = c.getId();
        Async.run(() -> withTexts(chatService.loadMessages(convId, 0)), batch -> {
            if (current == null || current.getId() != convId) {
                return;   // đã chuyển sang cuộc chat khác
            }
            messages.clear();
            appendBatch(batch);
            markRead(convId);
        }, err -> {
            Async.showError(err);
            reloadConversations();
        });
        messageField.requestFocusInWindow();
    }

    private void showEmptyChat() {
        current = null;
        nameLabel.setText("Chọn một cuộc trò chuyện");
        statusLabel.setVisible(false);
        membersLabel.setVisible(false);
        moreButton.setEnabled(false);
        searchButton.setEnabled(false);
        setInputEnabled(false);
        messages.clear();
        decrypted.clear();
        selectedIds.clear();
        updateSelectionBar();
        messageList.setLines(List.of(), false);
    }

    private void updateHeader() {
        ConversationSummary c = current;
        nameLabel.setText(c.getTitle());
        moreButton.setEnabled(true);
        searchButton.setEnabled(true);
        if (c.isGroup()) {
            statusLabel.setVisible(c.isEncrypted());
            statusLabel.setIcon(ChatIcons.lock(14, Theme.WARNING));
            statusLabel.setText("Đã mã hoá");
            statusLabel.setForeground(Theme.WARNING);
            membersLabel.setText(c.getMemberCount() + " thành viên");
            membersLabel.setVisible(true);
        } else {
            statusLabel.setVisible(true);
            statusLabel.setIcon(null);
            statusLabel.setText("● " + StatusCellRenderer.of(c.isOtherOnline()));
            statusLabel.setForeground(c.isOtherOnline() ? Theme.ONLINE : Theme.OFFLINE);
            membersLabel.setVisible(false);
        }

        // Menu ⋮: chat nhóm có Quản lý nhóm; chat riêng có Báo cáo spam và Chặn
        moreMenu.removeAll();
        if (c.isGroup()) {
            moreMenu.add(manageGroupItem);
            moreMenu.addSeparator();
            moreMenu.add(clearHistoryItem);
        } else {
            moreMenu.add(clearHistoryItem);
            if (c.getOtherUserId() != null) {
                moreMenu.add(reportSpamItem);
                moreMenu.add(blockItem);
            }
        }
        // Nhóm mã hoá: tin được mã hoá ở máy mình (GroupCrypto) nên gửi bình thường; riêng Gợi ý / Chỉnh câu
        // phải đưa nội dung lên máy chủ và LLM nên tắt để không lộ bản rõ.
        boolean llm = !c.isEncrypted();
        suggestButton.setEnabled(llm);
        polishButton.setEnabled(llm);
        suggestButton.setToolTipText(llm ? SUGGEST_TIP : NO_LLM_ENCRYPTED);
        polishButton.setToolTipText(llm ? POLISH_TIP : NO_LLM_ENCRYPTED);
    }

    private void setInputEnabled(boolean enabled) {
        messageField.setEnabled(enabled);
        sendButton.setEnabled(enabled);
        suggestButton.setEnabled(enabled);
        polishButton.setEnabled(enabled);
    }

    /** Tin vừa tải kèm nội dung đã giải mã của các tin mã hoá (tính ở luồng nền). */
    private record Batch(List<com.chatsystem.model.Message> messages, Map<Long, String> texts) {
    }

    /** Chạy ở luồng nền: giải mã các tin mã hoá ({@link GroupCrypto#textOf} có thể tải khoá nhóm từ máy chủ). */
    private static Batch withTexts(List<com.chatsystem.model.Message> list) {
        Map<Long, String> texts = new HashMap<>();
        for (com.chatsystem.model.Message m : list) {
            if (m.isEncrypted()) {
                texts.put(m.getId(), GroupCrypto.textOf(m));
            }
        }
        return new Batch(list, texts);
    }

    private void appendBatch(Batch batch) {
        decrypted.putAll(batch.texts());
        appendMessages(batch.messages());
    }

    /** Nội dung hiện của 1 tin: tin thường là nguyên văn, tin mã hoá là bản đã giải mã. */
    private String shownText(com.chatsystem.model.Message m) {
        if (!m.isEncrypted()) {
            return m.getContent();
        }
        return decrypted.getOrDefault(m.getId(), GroupCrypto.UNREADABLE);
    }

    /**
     * Thêm các tin mới (bỏ tin đã có theo id), xếp lại theo id, vẽ lại khung chat và cuộn xuống cuối.
     * Tin đẩy xuống có thể tới không theo thứ tự (tin của mình trả về trước tin người kia gửi sớm hơn),
     * nên không chỉ so với id cuối mà kiểm tra trùng rồi sắp xếp.
     */
    private void appendMessages(List<com.chatsystem.model.Message> list) {
        boolean added = false;
        for (com.chatsystem.model.Message m : list) {
            if (messages.stream().noneMatch(x -> x.getId() == m.getId())) {
                messages.add(m);
                lastMessageId = Math.max(lastMessageId, m.getId());
                added = true;
            }
        }
        if (added) {
            messages.sort(java.util.Comparator.comparingLong(com.chatsystem.model.Message::getId));
        }
        if (added || list.isEmpty()) {
            renderMessages();
        }
    }

    /** Dựng lại các dòng hiển thị: chèn dòng ngày ("Hôm nay", "Hôm qua", dd/MM/yyyy) khi sang ngày mới. */
    private void renderMessages() {
        int me = Session.currentUserId();
        boolean group = current != null && current.isGroup();
        List<Line> lines = new ArrayList<>();
        LocalDate lastDay = null;
        for (com.chatsystem.model.Message m : messages) {
            LocalDate day = m.getSentAt() == null ? null : m.getSentAt().toLocalDate();
            if (day != null && !day.equals(lastDay)) {
                lines.add(Line.day(dayLabel(day)));
                lastDay = day;
            }
            boolean mine = Objects.equals(m.getSenderId(), me);
            String sender = m.getSenderId() == null ? "Người dùng đã bị xoá" : m.getSenderName();
            String text = shownText(m);
            String time = m.getSentAt() == null ? "" : m.getSentAt().format(HOUR);
            lines.add(new Line(m.getId(), sender, text, time, mine, false));
        }
        messageList.setLines(lines, group);
        applySearch();
        scrollToBottom();
    }

    /** Tin mới máy chủ đẩy xuống (đã ở luồng Swing). */
    private void onIncomingMessage(com.chatsystem.model.Message m) {
        if (!isDisplayable()) {
            return;   // cửa sổ đã đóng (đăng xuất)
        }
        if (current != null && current.getId() == m.getConversationId()) {
            int convId = m.getConversationId();
            if (m.isEncrypted()) {
                // Giải mã ở luồng nền (có thể phải tải khoá mới của nhóm)
                Async.run(() -> withTexts(List.of(m)), batch -> {
                    if (current != null && current.getId() == convId) {
                        appendBatch(batch);
                    }
                }, err -> { });
            } else {
                appendMessages(List.of(m));
            }
            if (isShowing()) {
                markRead(convId);
            }
        }
        reloadConversations();   // tin cuối, giờ, số chưa đọc, cuộc chat mới lên đầu
    }

    /** mode=local: hỏi tin mới của cuộc chat đang mở. */
    private void pollNewMessages() {
        if (polling || current == null || !isShowing() || !Session.isLoggedIn()) {
            return;
        }
        polling = true;
        int convId = current.getId();
        long after = lastMessageId;
        Async.run(() -> withTexts(chatService.loadMessages(convId, after)), batch -> {
            polling = false;
            if (current != null && current.getId() == convId && !batch.messages().isEmpty()) {
                appendBatch(batch);
                markRead(convId);
                reloadConversations();
            }
        }, err -> polling = false);
    }

    private void markRead(int conversationId) {
        Async.run(() -> {
            chatService.markRead(conversationId);
            return true;
        }, ok -> reloadConversations(), err -> { });
    }

    // ================= Thao tác =================

    private void sendMessage() {
        if (current == null || !sendButton.isEnabled()) {
            return;
        }
        String text = messageField.getText();
        if (text.isBlank()) {
            return;
        }
        int convId = current.getId();
        boolean encrypted = current.isEncrypted();
        long before = lastMessageId;
        sendButton.setEnabled(false);
        Async.run(() -> {
            // Nhóm mã hoá: mã hoá ở máy mình rồi gửi bản mã; máy chủ không nhận bản rõ
            com.chatsystem.model.Message sent = encrypted
                    ? GroupCrypto.sendEncrypted(convId, text)
                    : chatService.sendText(convId, text);
            // Lấy luôn tin người khác gửi chen giữa mà khung chat chưa có (mode=local chưa kịp hỏi)
            List<com.chatsystem.model.Message> newer = new ArrayList<>(chatService.loadMessages(convId, before));
            newer.add(sent);
            Batch batch = withTexts(newer);
            if (encrypted) {
                batch.texts().put(sent.getId(), text.strip());   // tin của mình: đã có bản rõ, khỏi giải mã
            }
            return batch;
        }, batch -> {
            sendButton.setEnabled(true);
            messageField.setText("");
            messageField.requestFocusInWindow();
            if (current != null && current.getId() == convId) {
                appendBatch(batch);
            }
            reloadConversations();
        }, err -> {
            sendButton.setEnabled(true);
            Async.showError(err);
        });
    }

    /** Chuột phải 1 tin -> "Xoá tin nhắn": chỉ ẩn phía mình. */
    private void deleteMessage() {
        Component invoker = messageMenu.getInvoker();
        Bubble bubble = invoker instanceof Bubble b ? b
                : (Bubble) SwingUtilities.getAncestorOfClass(Bubble.class, invoker);
        if (bubble == null || current == null) {
            return;
        }
        long messageId = bubble.messageId;
        if (selectedIds.contains(messageId) && selectedIds.size() > 1) {
            deleteSelected();   // chuột phải vào 1 tin đang chọn: xoá cả các tin đang chọn
            return;
        }
        if (!confirm("Xoá tin nhắn này? Tin chỉ bị xoá ở phía bạn, người khác vẫn thấy.", "Xoá tin nhắn")) {
            return;
        }
        int convId = current.getId();
        Async.runVoid(() -> chatService.hideMessage(messageId), () -> {
            if (current != null && current.getId() == convId) {
                messages.removeIf(m -> m.getId() == messageId);
                selectedIds.remove(messageId);
                updateSelectionBar();
                renderMessages();
            }
            reloadConversations();
        });
    }

    /** Xoá mọi tin đang chọn trong 1 lần (chỉ ẩn phía mình). */
    private void deleteSelected() {
        if (current == null || selectedIds.isEmpty()) {
            return;
        }
        List<Long> ids = new ArrayList<>(selectedIds);
        if (!confirm("Xoá " + ids.size() + " tin nhắn đã chọn? Tin chỉ bị xoá ở phía bạn, người khác vẫn thấy.",
                "Xoá tin nhắn")) {
            return;
        }
        hideSelected(ids);
    }

    /** Gọi máy chủ ẩn các tin {@code ids} (đã xác nhận). */
    private void hideSelected(List<Long> ids) {
        int convId = current.getId();
        Async.run(() -> chatService.hideMessages(ids), n -> {
            if (current != null && current.getId() == convId) {
                messages.removeIf(m -> ids.contains(m.getId()));
                selectedIds.clear();
                updateSelectionBar();
                renderMessages();
            }
            reloadConversations();
        });
    }

    /** Ctrl + bấm 1 tin (hoặc bấm khi đang chọn): thêm / bỏ tin khỏi danh sách chọn. */
    private void toggleSelected(Bubble bubble) {
        if (!selectedIds.remove(bubble.messageId)) {
            selectedIds.add(bubble.messageId);
        }
        bubble.repaint();
        updateSelectionBar();
    }

    private void clearSelection() {
        if (selectedIds.isEmpty()) {
            return;
        }
        selectedIds.clear();
        updateSelectionBar();
        messageList.repaint();
    }

    private void updateSelectionBar() {
        int n = selectedIds.size();
        selectionLabel.setText("Đã chọn " + n + " tin nhắn  (Ctrl + bấm để chọn thêm, Esc để bỏ chọn)");
        deleteSelectedButton.setText(n > 1 ? "Xoá " + n + " tin" : "Xoá tin");
        if (selectionBar.isVisible() != (n > 0)) {
            selectionBar.setVisible(n > 0);
            revalidate();
        }
    }

    // ================= Gợi ý / Chỉnh câu (LLM) =================

    /** Nút "Gợi ý": máy chủ đọc các tin gần đây và nhờ LLM gợi ý; bấm 1 gợi ý thì điền vào ô nhập. */
    private void showSuggestions() {
        if (current == null || !suggestButton.isEnabled()) {
            return;
        }
        int convId = current.getId();
        suggestButton.setEnabled(false);
        suggestButton.setText("Đang gợi ý...");
        Async.run(() -> Services.llm().suggestReplies(convId), list -> {
            suggestButton.setText("Gợi ý");
            suggestButton.setEnabled(current != null && !current.isEncrypted());
            if (current == null || current.getId() != convId) {
                return;
            }
            if (list.isEmpty()) {
                JOptionPane.showMessageDialog(this, "LLM chưa đưa ra gợi ý nào, bạn thử lại nhé.", "Gợi ý",
                        JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            suggestMenu.removeAll();
            for (String text : list) {
                JMenuItem item = new JMenuItem(text.length() > 90 ? text.substring(0, 87) + "..." : text);
                item.setToolTipText(text);
                item.addActionListener(e -> {
                    messageField.setText(text);
                    messageField.requestFocusInWindow();
                });
                suggestMenu.add(item);
            }
            if (suggestButton.isShowing()) {
                suggestMenu.show(suggestButton, 0, -suggestMenu.getPreferredSize().height);
            }
        }, err -> {
            suggestButton.setText("Gợi ý");
            suggestButton.setEnabled(current != null && !current.isEncrypted());
            Async.showError(err);   // ví dụ thiếu khoá API: hiện đúng thông báo của dịch vụ
        });
    }

    /** Nút "Chỉnh câu": LLM viết lại câu đang gõ, điền lại ô nhập để người dùng sửa tiếp rồi tự gửi. */
    private void polishDraft() {
        if (current == null || !polishButton.isEnabled()) {
            return;
        }
        String draft = messageField.getText();
        if (draft.isBlank()) {
            JOptionPane.showMessageDialog(this, "Gõ câu cần chỉnh vào ô nhập trước.", "Chỉnh câu",
                    JOptionPane.INFORMATION_MESSAGE);
            messageField.requestFocusInWindow();
            return;
        }
        polishButton.setEnabled(false);
        polishButton.setText("Đang chỉnh...");
        Async.run(() -> Services.llm().polishDraft(draft), polished -> {
            polishButton.setText("Chỉnh câu");
            polishButton.setEnabled(current != null && !current.isEncrypted());
            if (messageField.getText().equals(draft)) {   // người dùng chưa sửa ô nhập trong lúc chờ
                messageField.setText(polished);
            }
            messageField.requestFocusInWindow();
        }, err -> {
            polishButton.setText("Chỉnh câu");
            polishButton.setEnabled(current != null && !current.isEncrypted());
            Async.showError(err);
        });
    }

    private void clearHistory() {
        if (current == null || !confirm("Xoá toàn bộ lịch sử cuộc trò chuyện với " + current.getTitle()
                + "?\nLịch sử chỉ bị xoá ở phía bạn, người khác vẫn thấy.", "Xoá toàn bộ lịch sử")) {
            return;
        }
        int convId = current.getId();
        Async.runVoid(() -> chatService.clearHistory(convId), () -> {
            if (current != null && current.getId() == convId) {
                messages.clear();
                renderMessages();
            }
            reloadConversations();
        });
    }

    /** Báo cáo spam người bên kia của chat riêng (dialog của Tài gửi báo cáo thật). */
    private void reportSpam() {
        if (current == null || current.isGroup() || current.getOtherUserId() == null) {
            return;
        }
        ReportSpamDialog.open(owner(), current.getOtherUserId(), current.getOtherUsername(), current.getTitle());
    }

    private void blockOther() {
        if (current == null || current.isGroup() || current.getOtherUserId() == null) {
            return;
        }
        ConversationSummary c = current;
        if (!confirm("Chặn " + c.getTitle() + " (" + c.getOtherUsername() + ")?\n"
                + "Hai bạn sẽ không còn là bạn bè và không nhắn tin cho nhau được nữa.", "Chặn")) {
            return;
        }
        Async.runVoid(() -> friendService.block(c.getOtherUserId()), () -> {
            JOptionPane.showMessageDialog(this, "Đã chặn " + c.getTitle() + ".", "Chặn",
                    JOptionPane.INFORMATION_MESSAGE);
            reloadConversations();
        });
    }

    private boolean confirm(String message, String title) {
        return JOptionPane.showConfirmDialog(this, message, title, JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    // ================= Tìm trong cuộc chat =================

    private void setSearchVisible(boolean visible) {
        searchBar.setVisible(visible);
        if (visible) {
            searchField.requestFocusInWindow();
        }
        applySearch();
        revalidate();
    }

    /**
     * Tô vàng chuỗi cần tìm trong các bong bóng (không phân biệt hoa thường và dấu) và cập nhật số kết quả.
     * Nhóm mã hoá cũng tìm được vì tìm trên nội dung đã giải mã ở máy mình.
     */
    private void applySearch() {
        String query = searchBar.isVisible() ? searchField.getText().trim() : "";
        messageList.highlight(query);
        matches = messageList.matchedBubbles();
        matchIndex = matches.size() - 1;   // tin khớp mới nhất (gần cuối khung chat)
        updateMatchLabel(query);
    }

    private void updateMatchLabel(String query) {
        searchCountLabel.setText(query.isEmpty() ? "" : matches.isEmpty() ? "0/0"
                : (matchIndex + 1) + "/" + matches.size());
        prevResultButton.setEnabled(matches.size() > 1);
        nextResultButton.setEnabled(matches.size() > 1);
    }

    /** Nút ↑ ↓: cuộn tới tin khớp trước / sau (vòng lại khi tới đầu / cuối). */
    private void showMatch(int index) {
        if (matches.isEmpty()) {
            return;
        }
        matchIndex = Math.floorMod(index, matches.size());
        scrollTo(matches.get(matchIndex));
        updateMatchLabel(searchField.getText().trim());
    }

    private void scrollTo(Bubble target) {
        Rectangle r = SwingUtilities.convertRectangle(target.getParent(), target.getBounds(), messageList);
        r.grow(0, Theme.PADDING * 2);   // chừa chỗ cho tên người gửi và giờ
        messageList.scrollRectToVisible(r);
    }

    /** true: lần cuộn tới sẽ nhảy tới tin khớp từ khoá thay vì cuối cuộc chat. */
    private boolean jumpToMatch;

    private void scrollToBottom() {
        SwingUtilities.invokeLater(() -> {
            messageList.revalidate();
            SwingUtilities.invokeLater(() -> {
                Bubble target = null;
                if (jumpToMessageId > 0) {
                    target = messageList.bubbleOf(jumpToMessageId);   // tin bấm ở màn "Tìm trong tin nhắn"
                    if (target != null && matches.contains(target)) {
                        matchIndex = matches.indexOf(target);
                        updateMatchLabel(searchField.getText().trim());
                    }
                }
                if (target == null && jumpToMatch && !matches.isEmpty()) {
                    target = matches.get(matchIndex);
                }
                if (target != null) {
                    jumpToMatch = false;
                    scrollTo(target);
                } else {
                    JScrollBar bar = messageScroll.getVerticalScrollBar();
                    bar.setValue(bar.getMaximum());
                }
            });
        });
    }

    // ================= Tiện ích =================

    /** "Hôm nay", "Hôm qua", hoặc dd/MM/yyyy. */
    static String dayLabel(LocalDate day) {
        LocalDate today = LocalDate.now();
        if (day.equals(today)) {
            return "Hôm nay";
        }
        if (day.equals(today.minusDays(1))) {
            return "Hôm qua";
        }
        return day.format(DAY);
    }

    /** Giờ ở danh sách hội thoại: HH:mm nếu hôm nay, "Hôm qua", dd/MM trong năm nay, còn lại dd/MM/yyyy. */
    static String shortTime(LocalDateTime t) {
        if (t == null) {
            return "";
        }
        LocalDate d = t.toLocalDate();
        LocalDate today = LocalDate.now();
        if (d.equals(today)) {
            return t.format(HOUR);
        }
        if (d.equals(today.minusDays(1))) {
            return "Hôm qua";
        }
        return d.getYear() == today.getYear() ? d.format(SHORT_DAY) : d.format(DAY);
    }

    /** Dòng phụ ở danh sách hội thoại: "Bạn: ...", "Tên: ..." (nhóm), hoặc nội dung tin cuối. */
    static String preview(ConversationSummary c, int me) {
        if (c.getLastAt() == null) {
            return c.isGroup() ? c.getMemberCount() + " thành viên" : "Chưa có tin nhắn";
        }
        String text = c.isLastEncrypted() ? "[Tin nhắn đã mã hoá]" : c.getLastContent().replace('\n', ' ');
        if (Objects.equals(c.getLastSenderId(), me)) {
            return "Bạn: " + text;
        }
        if (c.isGroup() && c.getLastSenderName() != null) {
            return firstName(c.getLastSenderName()) + ": " + text;
        }
        return text;
    }

    /** Tên gọi (chữ cuối của họ tên): "Trần Phước Tài" -> "Tài". */
    private static String firstName(String fullName) {
        String[] parts = fullName.trim().split("\\s+");
        return parts[parts.length - 1];
    }

    private static DocumentListener onChange(Runnable r) {
        return new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { r.run(); }
            public void removeUpdate(DocumentEvent e) { r.run(); }
            public void changedUpdate(DocumentEvent e) { r.run(); }
        };
    }

    private static JButton iconButton(Icon icon, String tooltip) {
        JButton b = UiUtil.button("");
        b.setIcon(icon);
        b.setToolTipText(tooltip);
        return b;
    }

    private static JMenuItem dangerItem(String text) {
        JMenuItem item = new JMenuItem(text);
        item.setForeground(Theme.DANGER);
        return item;
    }

    /** Hàng ngang các component, căn giữa theo chiều dọc. */
    private static JPanel centeredRow(JComponent... items) {
        JPanel row = new JPanel(new GridBagLayout());
        row.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(0, 0, 0, Theme.GAP);
        for (JComponent item : items) {
            row.add(item, c);
        }
        return row;
    }

    /** Cửa sổ chứa khung chat, làm chủ cho các dialog. */
    private Window owner() {
        return SwingUtilities.getWindowAncestor(this);
    }

    // ================= Getter để các màn khác gắn thêm sự kiện =================

    public JTextField getConversationSearchField() { return conversationSearchField; }
    public JList<ConversationSummary> getConversationList() { return conversationList; }
    public JButton getCreateGroupButton() { return createGroupButton; }
    public JButton getSearchButton() { return searchButton; }
    public JButton getMoreButton() { return moreButton; }
    public JTextField getSearchField() { return searchField; }
    public JButton getPrevResultButton() { return prevResultButton; }
    public JButton getNextResultButton() { return nextResultButton; }
    public JButton getSuggestButton() { return suggestButton; }
    public JButton getPolishButton() { return polishButton; }
    public JButton getDeleteSelectedButton() { return deleteSelectedButton; }
    public JTextField getMessageField() { return messageField; }
    public JButton getSendButton() { return sendButton; }
    public JMenuItem getDeleteMessageItem() { return deleteMessageItem; }
    public JMenuItem getClearHistoryItem() { return clearHistoryItem; }
    public JMenuItem getReportSpamItem() { return reportSpamItem; }
    public JMenuItem getBlockItem() { return blockItem; }
    public JMenuItem getManageGroupItem() { return manageGroupItem; }

    /** Cuộc chat đang mở (null nếu chưa chọn). */
    public ConversationSummary getCurrentConversation() { return current; }

    /** Nội dung các tin đang hiện trong khung chat, theo thứ tự (dùng khi chạy thử). */
    public List<String> getShownTexts() {
        List<String> out = new ArrayList<>();
        for (com.chatsystem.model.Message m : messages) {
            out.add(shownText(m));
        }
        return out;
    }

    /** Id các tin đang chọn để xoá nhiều tin (dùng khi chạy thử). */
    public Set<Long> getSelectedMessageIds() { return Set.copyOf(selectedIds); }

    /** Chọn / bỏ chọn 1 tin như Ctrl + bấm (dùng khi chạy thử). */
    public void toggleSelectedForTest(long messageId) {
        Bubble b = messageList.bubbleOf(messageId);
        if (b != null) {
            toggleSelected(b);
        }
    }

    /** Xoá các tin đang chọn, bỏ qua hộp xác nhận (dùng khi chạy thử). */
    public void deleteSelectedForTest() {
        if (current != null && !selectedIds.isEmpty()) {
            hideSelected(new ArrayList<>(selectedIds));
        }
    }

    /** Số tin khớp ô tìm trong cuộc chat và vị trí đang xem, dạng "2/5" (dùng khi chạy thử). */
    public String getSearchCountText() { return searchCountLabel.getText(); }

    /** Tin đang được viền vì mở từ màn "Tìm trong tin nhắn", 0 nếu không có (dùng khi chạy thử). */
    public long getJumpedMessageId() { return jumpToMessageId; }

    // ================= Kiểu dữ liệu hiển thị =================

    /** 1 tin nhắn trên khung chat, hoặc 1 dòng ngăn cách ngày ("Hôm nay"). */
    record Line(long messageId, String sender, String text, String time, boolean mine, boolean daySeparator) {
        static Line day(String label) {
            return new Line(0, null, label, null, false, true);
        }
    }

    // ================= Danh sách hội thoại =================

    private static class ConversationRenderer extends JPanel implements ListCellRenderer<ConversationSummary> {
        private final JLabel icon = new JLabel();
        private final JLabel name = new JLabel();
        private final JLabel time = UiUtil.muted("");
        private final JLabel preview = UiUtil.muted("");
        private final JLabel unread = new JLabel();

        ConversationRenderer() {
            super(new BorderLayout(Theme.GAP, 0));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
                    BorderFactory.createEmptyBorder(Theme.GAP + 4, Theme.GAP + 4, Theme.GAP + 4, Theme.GAP + 4)));
            name.setFont(Theme.FONT_BOLD);
            icon.setHorizontalAlignment(SwingConstants.CENTER);
            icon.setVerticalAlignment(SwingConstants.TOP);
            icon.setPreferredSize(new Dimension(ICON_SIZE + 4, ICON_SIZE + 4));
            unread.setFont(Theme.FONT_SMALL);
            unread.setForeground(Theme.PRIMARY);

            JPanel firstLine = new JPanel(new BorderLayout(Theme.GAP, 0));
            firstLine.setOpaque(false);
            firstLine.add(name, BorderLayout.CENTER);
            firstLine.add(time, BorderLayout.EAST);

            JPanel secondLine = new JPanel(new BorderLayout(Theme.GAP, 0));
            secondLine.setOpaque(false);
            secondLine.add(preview, BorderLayout.CENTER);
            secondLine.add(unread, BorderLayout.EAST);

            JPanel text = new JPanel(new GridLayout(2, 1, 0, 4));
            text.setOpaque(false);
            text.add(firstLine);
            text.add(secondLine);

            add(icon, BorderLayout.WEST);
            add(text, BorderLayout.CENTER);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends ConversationSummary> list,
                                                      ConversationSummary c, int index,
                                                      boolean selected, boolean focused) {
            if (c.isGroup()) {
                icon.setText(null);
                icon.setIcon(c.isEncrypted() ? ChatIcons.lock(ICON_SIZE, Theme.WARNING)
                        : ChatIcons.group(ICON_SIZE, Theme.MUTED_TEXT));
            } else {
                icon.setIcon(null);
                icon.setText("●");
                icon.setForeground(c.isOtherOnline() ? Theme.ONLINE : Theme.OFFLINE);
            }
            name.setText(c.getTitle());
            name.setForeground(selected ? Theme.PRIMARY : Theme.TEXT);
            time.setText(shortTime(c.getLastAt()));
            int me = Session.isLoggedIn() ? Session.currentUserId() : -1;
            preview.setText(preview(c, me));
            boolean hasUnread = c.getUnreadCount() > 0;
            preview.setFont(hasUnread ? Theme.FONT_BOLD : Theme.FONT_BODY);
            preview.setForeground(hasUnread ? Theme.TEXT : Theme.MUTED_TEXT);
            unread.setText(hasUnread ? (c.getUnreadCount() > 99 ? "99+" : String.valueOf(c.getUnreadCount())) : "");
            setBackground(selected ? Theme.BUBBLE_OTHER : Theme.SURFACE);
            return this;
        }
    }

    // ================= Danh sách tin nhắn =================

    /** Cột tin nhắn: tin nằm sát đáy khi ít, cuộn được khi nhiều; bề ngang luôn bằng khung chat. */
    private class MessageListPanel extends JPanel implements Scrollable {
        private final List<Bubble> bubbles = new ArrayList<>();

        MessageListPanel() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBackground(Theme.SURFACE);
            setBorder(UiUtil.padding(Theme.PADDING + 4));
            // Khung chat đổi bề ngang -> tính lại chiều cao các bong bóng
            addComponentListener(new java.awt.event.ComponentAdapter() {
                private int lastWidth = -1;

                @Override
                public void componentResized(java.awt.event.ComponentEvent e) {
                    if (getWidth() != lastWidth) {
                        lastWidth = getWidth();
                        SwingUtilities.invokeLater(MessageListPanel.this::revalidate);
                    }
                }
            });
        }

        void setLines(List<Line> lines, boolean showSender) {
            removeAll();
            bubbles.clear();
            add(Box.createVerticalGlue());
            for (Line m : lines) {
                if (m.daySeparator()) {
                    add(new DayRow(m.text()));
                } else {
                    MessageRow row = new MessageRow(m, showSender && !m.mine());
                    bubbles.add(row.bubble);
                    add(row);
                }
                add(Box.createVerticalStrut(Theme.GAP + 4));
            }
            revalidate();
            repaint();
        }

        private final List<Bubble> matched = new ArrayList<>();

        /** Tô chuỗi query trong mọi bong bóng, trả về tổng số chỗ khớp. */
        int highlight(String query) {
            int total = 0;
            matched.clear();
            for (Bubble b : bubbles) {
                int n = b.highlight(query);
                if (n > 0) {
                    matched.add(b);
                }
                total += n;
            }
            return total;
        }

        /** Các bong bóng có chỗ khớp ở lần tô gần nhất, theo thứ tự trên khung chat. */
        List<Bubble> matchedBubbles() {
            return List.copyOf(matched);
        }

        /** Bong bóng của tin {@code messageId}, null nếu không có trên khung chat. */
        Bubble bubbleOf(long messageId) {
            for (Bubble b : bubbles) {
                if (b.messageId == messageId) {
                    return b;
                }
            }
            return null;
        }

        /** Bề ngang dành cho tin nhắn (trừ lề). */
        int contentWidth() {
            Insets in = getInsets();
            int w = getWidth() - in.left - in.right;
            return w > 0 ? w : 640;
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }

        @Override
        public int getScrollableUnitIncrement(Rectangle r, int orientation, int direction) { return Theme.PADDING; }

        @Override
        public int getScrollableBlockIncrement(Rectangle r, int orientation, int direction) {
            return orientation == SwingConstants.VERTICAL ? r.height : r.width;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() { return true; }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            // ít tin: kéo cao bằng khung để glue đẩy tin xuống đáy
            return getParent() != null && getParent().getHeight() > getPreferredSize().height;
        }
    }

    /** Dòng "Hôm nay", "Hôm qua"... ở giữa khung chat. */
    private static class DayRow extends JPanel {
        DayRow(String label) {
            super(new BorderLayout());
            setOpaque(false);
            setAlignmentX(LEFT_ALIGNMENT);
            JLabel l = UiUtil.muted(label);
            l.setHorizontalAlignment(SwingConstants.CENTER);
            add(l);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }

    /** 1 tin nhắn: tên người gửi (nhóm), bong bóng, giờ gửi; tin của mình nằm bên phải. */
    private class MessageRow extends JPanel {
        final Bubble bubble;

        MessageRow(Line m, boolean showSender) {
            super(new BorderLayout());
            setOpaque(false);
            setAlignmentX(LEFT_ALIGNMENT);

            float align = m.mine() ? RIGHT_ALIGNMENT : LEFT_ALIGNMENT;
            JPanel column = new JPanel();
            column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
            column.setOpaque(false);

            if (showSender && m.sender() != null) {
                JLabel sender = UiUtil.muted(m.sender());
                sender.setAlignmentX(align);
                column.add(sender);
                column.add(Box.createVerticalStrut(4));
            }
            bubble = new Bubble(m.messageId(), m.text(), m.mine());
            bubble.setAlignmentX(align);
            column.add(bubble);
            column.add(Box.createVerticalStrut(4));
            JLabel time = UiUtil.muted(m.time());
            time.setAlignmentX(align);
            column.add(time);

            add(column, m.mine() ? BorderLayout.EAST : BorderLayout.WEST);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }

    /** Bong bóng bo góc 12px, padding 8×12, rộng theo nội dung nhưng không quá 60% khung chat. */
    private class Bubble extends JPanel {
        private static final int ARC = 24;   // bo góc 12px

        final long messageId;
        private final String text;
        private final Color textColor;
        /**
         * Ô chữ trong bong bóng. Dùng BasicTextPaneUI vì UI của một số Look &amp; Feel (Nimbus...)
         * luôn tô nền trắng cho ô chữ, đè lên màu bong bóng dù đã setOpaque(false).
         */
        private final JTextPane pane = new JTextPane() {
            @Override
            public void updateUI() {
                setUI(new javax.swing.plaf.basic.BasicTextPaneUI());
            }
        };

        Bubble(long messageId, String text, boolean mine) {
            super(new BorderLayout());
            this.messageId = messageId;
            this.text = text == null ? "" : text;
            this.textColor = mine ? Theme.BUBBLE_ME_TEXT : Theme.BUBBLE_OTHER_TEXT;
            setOpaque(false);
            setBackground(mine ? Theme.BUBBLE_ME : Theme.BUBBLE_OTHER);
            setBorder(BorderFactory.createEmptyBorder(Theme.GAP, Theme.GAP + 4, Theme.GAP, Theme.GAP + 4));

            pane.setText(this.text);
            pane.setFont(Theme.FONT_BODY);
            pane.setEditable(false);
            pane.setFocusable(false);
            pane.setOpaque(false);
            pane.setBorder(BorderFactory.createEmptyBorder());
            pane.setMargin(new Insets(0, 0, 0, 0));
            pane.setComponentPopupMenu(messageMenu);   // chuột phải -> "Xoá tin nhắn"
            setComponentPopupMenu(messageMenu);
            add(pane, BorderLayout.CENTER);
            highlight("");

            // Ctrl + bấm: chọn / bỏ chọn tin để xoá nhiều tin; đang có tin được chọn thì bấm thường cũng chọn
            MouseAdapter select = new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    if (SwingUtilities.isLeftMouseButton(e) && (e.isControlDown() || !selectedIds.isEmpty())) {
                        toggleSelected(Bubble.this);
                    }
                }
            };
            pane.addMouseListener(select);
            addMouseListener(select);
        }

        /** Tô vàng mọi chỗ khớp query (không phân biệt hoa thường), trả về số chỗ khớp. */
        int highlight(String query) {
            StyledDocument doc = pane.getStyledDocument();
            SimpleAttributeSet normal = new SimpleAttributeSet();
            StyleConstants.setForeground(normal, textColor);
            doc.setCharacterAttributes(0, doc.getLength(), normal, true);
            if (query == null || query.isEmpty()) {
                return 0;
            }
            SimpleAttributeSet found = new SimpleAttributeSet();
            StyleConstants.setBackground(found, Theme.HIGHLIGHT);
            StyleConstants.setForeground(found, Theme.TEXT);
            // Không phân biệt hoa thường và dấu: gõ "hop" tô cả "họp"
            String haystack = TextFold.fold(text);
            String needle = TextFold.fold(query);
            int count = 0;
            for (int i = haystack.indexOf(needle); i >= 0; i = haystack.indexOf(needle, i + needle.length())) {
                doc.setCharacterAttributes(i, needle.length(), found, true);
                count++;
            }
            return count;
        }

        @Override
        public Dimension getPreferredSize() {
            Insets in = getInsets();
            int padX = in.left + in.right;
            int max = (int) (messageList.contentWidth() * BUBBLE_MAX_RATIO) - padX;
            FontMetrics fm = pane.getFontMetrics(pane.getFont());
            int natural = 0;
            for (String line : text.split("\n")) {
                natural = Math.max(natural, fm.stringWidth(line));
            }
            int innerW = Math.max(Theme.PADDING * 2, Math.min(natural + 4, max));
            pane.setSize(innerW, Short.MAX_VALUE);   // đặt bề ngang để JTextPane tính chiều cao khi xuống dòng
            int innerH = pane.getPreferredSize().height;
            return new Dimension(innerW + padX, innerH + in.top + in.bottom);
        }

        @Override
        public Dimension getMaximumSize() { return getPreferredSize(); }

        @Override
        public Dimension getMinimumSize() { return getPreferredSize(); }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(getBackground());
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), ARC, ARC);
            boolean selected = selectedIds.contains(messageId);
            if (selected || (jumpToMessageId > 0 && messageId == jumpToMessageId)) {
                // Tin đang chọn để xoá: viền đỏ; tin mở từ màn "Tìm trong tin nhắn": viền cam
                g2.setStroke(new BasicStroke(3f));
                g2.setColor(selected ? Theme.DANGER : Theme.WARNING);
                g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, ARC, ARC);
            }
            g2.dispose();
        }
    }
}
