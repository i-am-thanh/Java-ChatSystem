package vn.chat.common.ui;

import com.formdev.flatlaf.FlatClientProperties;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.ActionListener;

public class FilterBar extends JPanel {

    private final JTextField searchField;
    private final JComboBox<String> filterCombo;
    private final JComboBox<String> sortCombo;
    private final JButton resetButton;
    private FilterChangeListener listener;

    public interface FilterChangeListener {
        void onFilterChanged(String searchQuery, String filterOption, String sortOption);
    }

    public FilterBar(String searchPlaceholder, String[] filterOptions, String[] sortOptions) {
        setLayout(new BorderLayout(12, 0));
        setBackground(AppTheme.SURFACE);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, AppTheme.BORDER),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));

        // Search text field
        searchField = new JTextField();
        searchField.setFont(AppFont.body());
        searchField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, searchPlaceholder != null ? searchPlaceholder : "Tìm kiếm...");
        searchField.putClientProperty(FlatClientProperties.TEXT_FIELD_SHOW_CLEAR_BUTTON, true);
        searchField.setPreferredSize(new Dimension(240, 36));

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) { notifyChange(); }
            @Override
            public void removeUpdate(DocumentEvent e) { notifyChange(); }
            @Override
            public void changedUpdate(DocumentEvent e) { notifyChange(); }
        });

        add(searchField, BorderLayout.WEST);

        // Right side controls (filter, sort, reset)
        JPanel rightPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightPanel.setOpaque(false);

        if (filterOptions != null && filterOptions.length > 0) {
            JLabel filterLbl = new JLabel("Lọc:");
            filterLbl.setFont(AppFont.bodyBold());
            filterLbl.setForeground(AppTheme.TEXT_SECONDARY);
            rightPanel.add(filterLbl);

            filterCombo = new JComboBox<>(filterOptions);
            filterCombo.setFont(AppFont.body());
            filterCombo.setPreferredSize(new Dimension(150, 34));
            filterCombo.addActionListener(e -> notifyChange());
            rightPanel.add(filterCombo);
        } else {
            filterCombo = null;
        }

        if (sortOptions != null && sortOptions.length > 0) {
            JLabel sortLbl = new JLabel("Sắp xếp:");
            sortLbl.setFont(AppFont.bodyBold());
            sortLbl.setForeground(AppTheme.TEXT_SECONDARY);
            rightPanel.add(sortLbl);

            sortCombo = new JComboBox<>(sortOptions);
            sortCombo.setFont(AppFont.body());
            sortCombo.setPreferredSize(new Dimension(160, 34));
            sortCombo.addActionListener(e -> notifyChange());
            rightPanel.add(sortCombo);
        } else {
            sortCombo = null;
        }

        resetButton = AppTheme.createSecondaryButton("Đặt lại");
        resetButton.setPreferredSize(new Dimension(80, 34));
        resetButton.addActionListener(e -> reset());
        rightPanel.add(resetButton);

        add(rightPanel, BorderLayout.EAST);
    }

    public void setFilterChangeListener(FilterChangeListener listener) {
        this.listener = listener;
    }

    public String getSearchQuery() {
        return searchField.getText().trim();
    }

    public String getSelectedFilter() {
        return filterCombo != null && filterCombo.getSelectedItem() != null ? filterCombo.getSelectedItem().toString() : "";
    }

    public String getSelectedSort() {
        return sortCombo != null && sortCombo.getSelectedItem() != null ? sortCombo.getSelectedItem().toString() : "";
    }

    public void reset() {
        searchField.setText("");
        if (filterCombo != null && filterCombo.getItemCount() > 0) {
            filterCombo.setSelectedIndex(0);
        }
        if (sortCombo != null && sortCombo.getItemCount() > 0) {
            sortCombo.setSelectedIndex(0);
        }
        notifyChange();
    }

    private void notifyChange() {
        if (listener != null) {
            listener.onFilterChanged(getSearchQuery(), getSelectedFilter(), getSelectedSort());
        }
    }
}

