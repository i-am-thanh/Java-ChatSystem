package vn.chat.common.ui;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import java.awt.*;

public class DataTable extends JPanel {

    private final JTable table;
    private final DefaultTableModel model;
    private final JScrollPane scrollPane;

    public DataTable(String[] columnNames) {
        setLayout(new BorderLayout());
        setBackground(AppTheme.SURFACE);

        model = new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        table = new JTable(model);
        table.setFont(AppFont.body());
        table.setRowHeight(36);
        table.setGridColor(AppTheme.BORDER);
        table.setShowGrid(true);
        table.setShowVerticalLines(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setSelectionBackground(AppTheme.PRIMARY_LIGHT);
        table.setSelectionForeground(AppTheme.PRIMARY_DARK);

        JTableHeader header = table.getTableHeader();
        header.setFont(AppFont.bodyBold());
        header.setBackground(AppTheme.BACKGROUND);
        header.setForeground(AppTheme.TEXT_PRIMARY);
        header.setPreferredSize(new Dimension(header.getPreferredSize().width, 38));
        header.setReorderingAllowed(false);

        // Center align table cell content padding
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                return c;
            }
        };
        table.setDefaultRenderer(Object.class, renderer);

        scrollPane = new JScrollPane(table);
        scrollPane.setBorder(BorderFactory.createLineBorder(AppTheme.BORDER));
        scrollPane.getViewport().setBackground(Color.WHITE);

        add(scrollPane, BorderLayout.CENTER);
    }

    public JTable getTable() {
        return table;
    }

    public DefaultTableModel getModel() {
        return model;
    }

    public JScrollPane getScrollPane() {
        return scrollPane;
    }

    public void clear() {
        model.setRowCount(0);
    }

    public void addRow(Object[] rowData) {
        model.addRow(rowData);
    }

    public int getSelectedRow() {
        return table.getSelectedRow();
    }

    public Object getValueAt(int row, int col) {
        return model.getValueAt(row, col);
    }

    public void setColumnWidth(int colIndex, int width) {
        if (colIndex >= 0 && colIndex < table.getColumnModel().getColumnCount()) {
            table.getColumnModel().getColumn(colIndex).setPreferredWidth(width);
        }
    }
}

