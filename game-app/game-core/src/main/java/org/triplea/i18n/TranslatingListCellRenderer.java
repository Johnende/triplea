package org.triplea.i18n;

import java.awt.Component;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JList;

/**
 * Shows the entries of a combo box or list translated while the values themselves stay English, for
 * values that are also identifiers (e.g. player types "Human", "Hard (AI)"). Entries that are not
 * texts are shown by their text, {@link Object#toString()}.
 */
public class TranslatingListCellRenderer extends DefaultListCellRenderer {
  private static final long serialVersionUID = 1L;

  @Override
  public Component getListCellRendererComponent(
      final JList<?> list,
      final Object value,
      final int index,
      final boolean isSelected,
      final boolean cellHasFocus) {
    final Object shown = value == null ? null : Texts.t(value.toString());
    return super.getListCellRendererComponent(list, shown, index, isSelected, cellHasFocus);
  }
}
