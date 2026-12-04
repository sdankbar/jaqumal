/**
 * The MIT License
 * Copyright © 2020 Stephen Dankbar
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package com.github.sdankbar.qml.models.list;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import com.github.sdankbar.qml.JQMLApplication;
import com.github.sdankbar.qml.JVariant;
import com.github.sdankbar.qml.eventing.builtin.BuiltinEventProcessor;
import com.github.sdankbar.qml.eventing.builtin.ListFilterChangedEvent;
import com.github.sdankbar.qml.eventing.builtin.RequestScrollListToPositionEvent.PositionMode;
import com.github.sdankbar.qml.models.AbstractJQMLMapModel.PutMode;
import com.github.sdankbar.qml.models.list.JQMLListViewModel.SelectionListener;
import com.github.sdankbar.qml.models.list.JQMLListViewModel.SelectionMode;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;

/**
 * A list-view model with built-in type-to-filter support.
 * <p>
 * Owns the complete, unfiltered set of rows (the <em>backing</em> list) and presents only the rows matching the
 * current filter to the QML-bound {@link JQMLListViewModel} (obtainable via {@link #getViewModel()} and typically
 * paired with the {@code JFilterableListView} QML type). Unlike filtering by re-assigning a plain list view model,
 * selection here is tracked against the backing rows by an id value, so a selected row that is filtered out of view is
 * <em>not</em> deselected: it stays selected and reappears (still selected) when the filter no longer hides it. This
 * removes the need for callers to hand-maintain "hidden selection" state.
 * <p>
 * <b>Index vs id:</b> the delegated selection/positioning methods that take an {@code int index}
 * ({@link #select(int)}, {@link #positionViewAtIndex(int, PositionMode)}, {@link #getSelectedIndices()}) operate in
 * <em>visible</em> index space, i.e. indices into the currently filtered view. The durable selection is available in
 * backing space via {@link #getSelectedIds()} and {@link #getSelectedValues(Object)}, which include selections that
 * are currently hidden by the filter. Mutate the contents through {@link #setContents(List)} rather than the raw
 * {@link JQMLListModel} so the backing list remains the source of truth.
 *
 * @param <K> Key (role) type for the list model. Must contain the key "is_selected".
 */
public final class JQMLFilterableListViewModel<K> implements BuiltinEventProcessor {

	/**
	 * Builds a case-insensitive, substring (unanchored) predicate for filterText where '*' is a wildcard matching any
	 * sequence of characters and every other character is treated literally. Blank/null text matches everything.
	 *
	 * @param filterText The user-entered filter text.
	 * @return A predicate returning true when a value matches the filter.
	 */
	public static Predicate<String> buildSubstringWildcardPredicate(final String filterText) {
		final String trimmed = filterText == null ? "" : filterText.trim();
		if (trimmed.isEmpty()) {
			return v -> true;
		}

		// Quote the whole text so every character is literal, then turn each '*' into a wildcard by closing the quote,
		// inserting ".*" and reopening it. Pattern.quote only ever adds \Q, \E and backslashes, never a '*', so every '*'
		// left in the quoted string came from the filter text.
		final String regex = Pattern.quote(trimmed).replace("*", "\\E.*\\Q");

		final Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
		return v -> pattern.matcher(v == null ? "" : v).find();
	}

	/**
	 * Built-in filter: a row matches if any of matchKeys' values matches the filter text. The text's regex is compiled
	 * once per filter pass (outer lambda) and the result is reused to test every row (inner lambda).
	 */
	private static <K> RowFilter<K> substringFilter(final Collection<K> matchKeys) {
		final ImmutableList<K> keys = ImmutableList.copyOf(matchKeys);
		return text -> {
			final Predicate<String> matches = buildSubstringWildcardPredicate(text);
			return row -> {
				for (final K key : keys) {
					final JVariant v = row.get(key);
					if (v != null && matches.test(v.asString(""))) {
						return true;
					}
				}
				return false;
			};
		};
	}

	/**
	 * Builds a row test for one filter text, so any per-text setup (e.g. compiling a regex) happens once per filter pass
	 * rather than once per row.
	 */
	private interface RowFilter<K> {
		Predicate<Map<K, JVariant>> forText(String text);
	}

	/** Root-value key under which the current filter text is published for the paired QML to observe. */
	private static final String FILTER_TEXT_KEY = "filterText";

	/**
	 * Root-value key for the actual selection count: all selected rows including any hidden by an active filter. This
	 * overrides the inner view model's own {@code selectionCount} (which counts only currently-visible selected rows),
	 * so {@code model.root.selectionCount} means the whole selection and does not change when a selection is filtered
	 * out of view.
	 */
	private static final String SELECTION_COUNT_KEY = "selectionCount";

	/**
	 * Root-value key for the count of selected rows that are currently VISIBLE (not hidden by the filter). Published in
	 * addition to {@link #SELECTION_COUNT_KEY} for the rare caller that needs the visible subset's size.
	 */
	private static final String VISIBLE_SELECTION_COUNT_KEY = "visibleSelectionCount";

	private final JQMLListViewModel<K> viewModel;
	private final K idKey;

	/** The complete, unfiltered rows in their canonical order. */
	private final List<Map<K, JVariant>> backingRows = new ArrayList<>();
	/** Id values (idKey) that are currently selected, whether or not they are visible under the filter. */
	private final Set<JVariant> selectedIds = new LinkedHashSet<>();

	private final RowFilter<K> rowFilter;
	private String filterText = "";
	/** Guards the selection listener so filter-driven (re)selection does not mutate {@link #selectedIds}. */
	private boolean applyingFilter = false;
	/**
	 * When true (default), applying a filter that changes which selected rows are VISIBLE emits one consolidated
	 * selection event so listeners reflecting the visible selection (a detail panel, combo boxes) update. Set false for
	 * lists whose selection listener writes the adaptation and therefore must not react to a pure filter.
	 */
	private boolean notifyOnVisibleSelectionChange = true;

	/**
	 * Creates a filterable model whose default filter matches filterText (case-insensitive substring, '*' wildcard)
	 * against any of the provided match keys.
	 *
	 * @param modelName Name of the underlying QML model.
	 * @param keys The role keys; must contain "is_selected".
	 * @param app The application.
	 * @param mode The selection mode.
	 * @param putMode The put mode.
	 * @param idKey The role whose value uniquely identifies a row; used to track selection across filtering.
	 * @param matchKeys The roles whose values are tested against the filter text; a row matches if any value matches.
	 */
	public JQMLFilterableListViewModel(final String modelName, final ImmutableSet<K> keys,
			final JQMLApplication<?> app, final SelectionMode mode, final PutMode putMode, final K idKey,
			final Collection<K> matchKeys) {
		// Create the inner model through the factory so it is registered under modelName like any other list view model.
		this.viewModel = app.getModelFactory().createListViewModel(modelName, keys, mode, putMode);
		this.idKey = Objects.requireNonNull(idKey, "idKey is null");
		this.rowFilter = substringFilter(Objects.requireNonNull(matchKeys, "matchKeys is null"));

		// Publish the initial (empty) filter text so the paired QML can bind its filter field to it.
		viewModel.getModel().putRootValue(FILTER_TEXT_KEY, new JVariant(filterText));
		// Publish the initial (zero) selection counts so a QML count label can bind to them.
		publishSelectionCounts();

		// Track user-driven selection changes in backing space so they survive re-filtering.
		viewModel.registerSelectionListener((changed, selectedIndices, selected) -> {
			if (!applyingFilter) {
				syncSelectedIdsFromView();
			}
		});

		// Receive filter-text changes from the paired JFilterableListView QML type directly, so callers do not
		// need to wire up an invokable to relay the text back to setFilterText.
		app.getEventDispatcher().register(ListFilterChangedEvent.class, this);
	}

	// ---- Filter API -------------------------------------------------------------------------------------------

	/**
	 * Replaces the complete backing rows and re-applies the current filter. Selection is preserved by id value:
	 * previously selected rows still present (by id) remain selected; selections whose id is gone are dropped.
	 *
	 * @param rows The complete, unfiltered, ordered rows.
	 */
	public void setContents(final List<Map<K, JVariant>> rows) {
		backingRows.clear();
		backingRows.addAll(rows);
		final Set<JVariant> availableIds = new LinkedHashSet<>();
		for (final Map<K, JVariant> row : backingRows) {
			availableIds.add(row.get(idKey));
		}
		selectedIds.retainAll(availableIds);
		applyFilterInternal();
	}

	/**
	 * Convenience for the common single-role list: replaces the backing rows with one row per string, storing each
	 * string under the {@code idKey} role. Equivalent to building single-entry maps and calling {@link #setContents}.
	 * Selection is preserved by value (see {@link #setContents}). Use this when the list's only meaningful role is the
	 * id/display text; use {@link #setContents(List)} when rows carry additional roles.
	 *
	 * @param values The complete, unfiltered, ordered display/id values.
	 */
	public void setValues(final List<String> values) {
		final List<Map<K, JVariant>> rows = new ArrayList<>(values.size());
		for (final String value : values) {
			rows.add(ImmutableMap.of(idKey, new JVariant(value)));
		}
		setContents(rows);
	}

	/**
	 * Sets the filter text and re-applies the filter. Rows not matching are hidden from the view but retain their
	 * selection (tracked by id) so they reappear selected when shown again.
	 *
	 * @param text The filter text; blank shows all rows.
	 */
	public void setFilterText(final String text) {
		filterText = text == null ? "" : text;
		// Publish the current filter text as a root value so the paired JFilterableListView QML can keep its filter
		// text field in sync when the filter is changed programmatically (e.g. clearFilter()).
		viewModel.getModel().putRootValue(FILTER_TEXT_KEY, new JVariant(filterText));
		applyFilterInternal();
	}

	/**
	 * Clears the filter (shows all rows).
	 */
	public void clearFilter() {
		setFilterText("");
	}

	/**
	 * Controls whether applying a filter that changes which selected rows are visible emits a single consolidated
	 * selection event. Default is true, which suits lists whose selection only drives a display (a detail panel, combo
	 * boxes) — filtering the selected row out of view then notifies listeners so they can clear. Set false for lists
	 * whose selection listener writes the adaptation: for those, a pure filter must not trigger a write, and hidden
	 * selections are preserved regardless.
	 *
	 * @param notify True to emit a consolidated event on visible-selection change (default); false to stay silent.
	 */
	public void setNotifyOnVisibleSelectionChange(final boolean notify) {
		notifyOnVisibleSelectionChange = notify;
	}

	/**
	 * @return The current filter text.
	 */
	public String getFilterText() {
		return filterText;
	}

	/**
	 * Handles filter-text changes fired by the paired {@code JFilterableListView} QML type. Applies the new text only
	 * when the event targets this model.
	 *
	 * @param e The filter-changed event.
	 */
	@Override
	public void handle(final ListFilterChangedEvent e) {
		if (viewModel.getModel().getModelName().equals(e.getModelName())) {
			setFilterText(e.getFilterText());
		}
	}

	// ---- Selection accessors (backing space) ------------------------------------------------------------------

	/**
	 * @return The id values of all selected rows, including those currently hidden by the filter, in selection order.
	 */
	public ImmutableList<JVariant> getSelectedIds() {
		return ImmutableList.copyOf(selectedIds);
	}

	/**
	 * Returns the values of the given role for all selected rows (including those hidden by the filter).
	 *
	 * @param key The role to read from each selected row.
	 * @return Selected values in selection order (missing values skipped).
	 */
	public ImmutableList<JVariant> getSelectedValues(final K key) {
		Objects.requireNonNull(key, "key is null");
		final ImmutableList.Builder<JVariant> b = ImmutableList.builder();
		for (final Map<K, JVariant> row : backingRows) {
			if (selectedIds.contains(row.get(idKey))) {
				final JVariant v = row.get(key);
				if (v != null) {
					b.add(v);
				}
			}
		}
		return b.build();
	}

	/**
	 * Convenience over {@link #getSelectedValues(Object)} for string-valued roles: returns the selected rows' values
	 * for the given role as strings (including selections hidden by the filter), in selection order. A missing/non-string
	 * value maps to "".
	 *
	 * @param key The role to read from each selected row.
	 * @return Selected values as strings, in selection order.
	 */
	public ImmutableList<String> getSelectedStringValues(final K key) {
		return getSelectedValues(key).stream().map(v -> v.asString("")).collect(ImmutableList.toImmutableList());
	}

	/**
	 * Returns the given role's value for the first selected row (in selection order), including a selection currently
	 * hidden by the filter. Convenient for single-select lists where at most one row is selected.
	 *
	 * @param key The role to read.
	 * @return The first selected value, or empty if nothing is selected.
	 */
	public Optional<JVariant> getFirstSelectedValue(final K key) {
		return getSelectedValues(key).stream().findFirst();
	}

	/**
	 * String form of {@link #getFirstSelectedValue(Object)}: the first selected row's value for the given role as a
	 * string, including a selection hidden by the filter.
	 *
	 * @param key The role to read.
	 * @return The first selected value as a string, or empty if nothing is selected.
	 */
	public Optional<String> getFirstSelectedStringValue(final K key) {
		return getSelectedStringValues(key).stream().findFirst();
	}

	/**
	 * Selects the backing row with the given id, whether or not it is currently visible (a row hidden by the active
	 * filter can still be selected). The id must belong to a row currently in the backing list: an id with no matching
	 * backing row is ignored, so the model never holds a "selected" id that is not in the list. To preserve a selection
	 * across a {@link #setContents(List)} that omits the row (e.g. an app that temporarily drops rows), re-select it
	 * once the row is added back. In SINGLE mode this replaces any existing selection (only when the id is accepted).
	 *
	 * @param id The idKey value of the row to select.
	 */
	public void selectById(final JVariant id) {
		if (viewModel.getSelectionMode() == SelectionMode.NONE) {
			return;
		}
		// Enforce the invariant selectedIds ⊆ backing ids: reject ids that are not present in the backing list. A row
		// merely hidden by the filter is still in backingRows and remains selectable.
		boolean present = false;
		for (final Map<K, JVariant> row : backingRows) {
			if (id.equals(row.get(idKey))) {
				present = true;
				break;
			}
		}
		if (!present) {
			return;
		}
		if (viewModel.getSelectionMode() == SelectionMode.SINGLE) {
			selectedIds.clear();
		}
		selectedIds.add(id);
		applyFilterInternal();
	}

	// ---- Delegated view API (visible-index space) -------------------------------------------------------------

	/**
	 * @return The underlying view model (bound to the QML JFilterableListView). Its contents are the filtered subset.
	 */
	public JQMLListViewModel<K> getViewModel() {
		return viewModel;
	}

	/**
	 * @return The read-only underlying list model. Prefer {@link #setContents(List)} for mutation.
	 */
	public JQMLListModel<K> getModel() {
		return viewModel.getModel();
	}

	/**
	 * Selects the item at the given <em>visible</em> index.
	 *
	 * @param index Index into the currently filtered view.
	 */
	public void select(final int index) {
		viewModel.select(index);
	}

	/**
	 * Deselects the item at the given <em>visible</em> index.
	 *
	 * @param index Index into the currently filtered view.
	 */
	public void deselect(final int index) {
		viewModel.deselect(index);
	}

	/**
	 * Deselects all rows — both visible and any hidden by an active filter. "Deselect all" means the whole selection,
	 * so this clears the backing-space selection set; a filtered-out selection is not silently left behind. To deselect
	 * a specific visible row, use {@link #deselect(int)}.
	 */
	public void deselectAll() {
		selectedIds.clear();
		applyFilterInternal();
	}

	/**
	 * Returns only the selected rows that are currently VISIBLE (not hidden by the filter), in view order. For the full
	 * selection including filtered-out rows, use {@link #getSelectedValues(Object)} / {@link #getSelectedIds()}.
	 *
	 * @return The currently-visible selected rows, in view order.
	 */
	public ImmutableList<Map<K, JVariant>> getVisibleSelected() {
		return viewModel.getSelected();
	}

	/**
	 * @return Indices of the selected visible rows, in view order.
	 */
	public ImmutableList<Integer> getSelectedIndices() {
		return viewModel.getSelectedIndices();
	}

	/**
	 * Registers a selection listener on the underlying view model. Callbacks report visible selection state.
	 *
	 * @param l The listener.
	 */
	public void registerSelectionListener(final SelectionListener<K> l) {
		viewModel.registerSelectionListener(l);
	}

	/**
	 * Scrolls the view to the given visible index.
	 *
	 * @param index Index into the currently filtered view.
	 * @param mode Scrolling behavior.
	 */
	public void positionViewAtIndex(final int index, final PositionMode mode) {
		viewModel.positionViewAtIndex(index, mode);
	}

	/**
	 * Scrolls the view to the first selected visible item.
	 *
	 * @param mode Scrolling behavior.
	 */
	public void positionViewAtFirstSelectedIndex(final PositionMode mode) {
		viewModel.positionViewAtFirstSelectedIndex(mode);
	}

	// ---- Internal ---------------------------------------------------------------------------------------------

	private void syncSelectedIdsFromView() {
		final ImmutableList<Map<K, JVariant>> visibleSelected = viewModel.getSelected();

		// SINGLE selection means exactly one selected item anywhere in the backing list. When the user selects a
		// visible row, any previously selected (possibly hidden) row must be dropped, so collapse to just the visible
		// selection. If nothing visible is selected, the model deselected the visible row and single-select is empty.
		if (viewModel.getSelectionMode() == SelectionMode.SINGLE) {
			selectedIds.clear();
			for (final Map<K, JVariant> row : visibleSelected) {
				selectedIds.add(row.get(idKey));
			}
			publishSelectionCounts();
			return;
		}

		// MULTIPLE: the visible rows are authoritative for their own selection; ids not currently visible (hidden by
		// the filter) are left untouched so they are preserved.
		final Set<JVariant> visibleIds = new LinkedHashSet<>();
		for (final Map<K, JVariant> row : viewModel.getModel()) {
			visibleIds.add(row.get(idKey));
		}
		selectedIds.removeAll(visibleIds);
		for (final Map<K, JVariant> row : visibleSelected) {
			selectedIds.add(row.get(idKey));
		}
		publishSelectionCounts();
	}

	private void applyFilterInternal() {
		// The set of currently-VISIBLE selected ids before the rebuild. Used to decide whether to emit a single
		// consolidated selection event afterwards (see below).
		final Set<JVariant> visibleSelectedBefore = visibleSelectedIds();

		// applyingFilter stays true for the whole method (including the consolidated fire below) so the internal
		// selection listener never runs syncSelectedIdsFromView on filter-driven churn — that would rebuild selectedIds
		// from the visible rows only and drop hidden selections. selectedIds is the source of truth here.
		applyingFilter = true;
		// A filter changes only which rows are VISIBLE, not which ids are selected (tracked in backing space). Suppress
		// listener notifications during the rebuild so the assign()/reselect churn does not fire per-row selection
		// callbacks — critical for lists whose selection listener writes the adaptation (it must not react to, or worse
		// re-enter during, filtering and observe a half-rebuilt selection).
		final boolean priorSuppressed = viewModel.setSelectionNotificationsSuppressed(true);
		try {
			final Predicate<Map<K, JVariant>> passes = rowFilter.forText(filterText);
			final List<Map<K, JVariant>> visible = new ArrayList<>();
			for (final Map<K, JVariant> row : backingRows) {
				if (passes.test(row)) {
					visible.add(row);
				}
			}
			// Assign clears selection; we reselect from the tracked id set below so hidden selections are preserved.
			viewModel.assign(visible, idKey, JQMLListViewModel.AssignMode.CLEAR_SELECTION);
			int i = 0;
			for (final Map<K, JVariant> row : viewModel.getModel()) {
				if (selectedIds.contains(row.get(idKey))) {
					viewModel.select(i);
				}
				++i;
			}

			// Restore notifications, then — if the filter changed which selected rows are VISIBLE (e.g. the selected
			// item scrolled out of view, or came back in) — emit exactly ONE consolidated selection event so listeners
			// that reflect the visible selection (a detail panel, combo boxes) update. This fires with the rebuild
			// complete and applyingFilter still true, so it neither observes a half-rebuilt state nor triggers the
			// internal sync. Backing-space selection is unchanged by a pure filter.
			viewModel.setSelectionNotificationsSuppressed(priorSuppressed);
			if (notifyOnVisibleSelectionChange && !visibleSelectedBefore.equals(visibleSelectedIds())) {
				viewModel.notifySelectionChanged(ImmutableSet.copyOf(viewModel.getSelectedIndices()));
			}
		} finally {
			viewModel.setSelectionNotificationsSuppressed(priorSuppressed);
			applyingFilter = false;
		}
		publishSelectionCounts();
	}

	/**
	 * Publishes the selection counts as root values. {@code selectionCount} is the actual (full) selection count and
	 * OVERRIDES the inner view model's own selectionCount (which counts only visible rows), so a QML count label bound
	 * to selectionCount survives filtering. {@code visibleSelectionCount} is the currently-visible subset's size.
	 */
	private void publishSelectionCounts() {
		viewModel.getModel().putRootValue(SELECTION_COUNT_KEY, new JVariant(selectedIds.size()));
		// Count the selected ids whose row currently passes the filter (i.e. is visible). Derived from selectedIds +
		// the predicate rather than the view's is_selected state so it is correct immediately after a rebuild.
		final Predicate<Map<K, JVariant>> passes = rowFilter.forText(filterText);
		int visible = 0;
		for (final Map<K, JVariant> row : backingRows) {
			if (selectedIds.contains(row.get(idKey)) && passes.test(row)) {
				++visible;
			}
		}
		viewModel.getModel().putRootValue(VISIBLE_SELECTION_COUNT_KEY, new JVariant(visible));
	}

	/** @return The ids of the currently-visible selected rows. */
	private Set<JVariant> visibleSelectedIds() {
		final Set<JVariant> ids = new LinkedHashSet<>();
		for (final Map<K, JVariant> row : viewModel.getSelected()) {
			ids.add(row.get(idKey));
		}
		return ids;
	}
}
