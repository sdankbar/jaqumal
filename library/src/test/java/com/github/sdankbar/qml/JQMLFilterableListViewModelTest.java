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
package com.github.sdankbar.qml;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Map;

import org.junit.After;
import org.junit.Test;

import com.github.sdankbar.qml.eventing.NullEventFactory;
import com.github.sdankbar.qml.eventing.builtin.ListFilterChangedEvent;
import com.github.sdankbar.qml.models.AbstractJQMLMapModel.PutMode;
import com.github.sdankbar.qml.models.list.JQMLFilterableListViewModel;
import com.github.sdankbar.qml.models.list.JQMLListViewModel.SelectionMode;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;

/**
 * Tests JQMLFilterableListViewModel: filtering hides/shows rows while selection is preserved by id across the filter.
 */
public class JQMLFilterableListViewModelTest {

	private enum Roles {
		name, is_selected;
	}

	@After
	public void cleanup() {
		JQMLApplication.delete();
	}

	/** Creates a filterable model via the factory, using the built-in substring filter on the "name" role. */
	private static JQMLFilterableListViewModel<Roles> newModel(final SelectionMode mode) {
		final JQMLApplication<Object> app = JQMLApplication.create(new String[0], new NullEventFactory<>());
		return app.getModelFactory().createFilterableListViewModel("list_view", Roles.class, mode,
				PutMode.RETURN_PREVIOUS_VALUE, Roles.name, ImmutableList.of(Roles.name));
	}

	private static Map<Roles, JVariant> row(final String name) {
		return ImmutableMap.of(Roles.name, new JVariant(name));
	}

	private static ImmutableList<String> visibleNames(final JQMLFilterableListViewModel<Roles> model) {
		final ImmutableList.Builder<String> b = ImmutableList.builder();
		for (final Map<Roles, JVariant> r : model.getModel()) {
			b.add(r.get(Roles.name).asString());
		}
		return b.build();
	}

	private static ImmutableList<String> selectedIdStrings(final JQMLFilterableListViewModel<Roles> model) {
		return model.getSelectedIds().stream().map(v -> v.asString("")).collect(ImmutableList.toImmutableList());
	}

	private static ImmutableList<String> visibleSelectedNames(final JQMLFilterableListViewModel<Roles> model) {
		return model.getVisibleSelected().stream().map(m -> m.get(Roles.name).asString())
				.collect(ImmutableList.toImmutableList());
	}

	private static int selectionCount(final JQMLFilterableListViewModel<Roles> model) {
		return model.getModel().getRootValue("selectionCount").map(v -> v.asInteger(0)).orElse(0).intValue();
	}

	private static int visibleSelectionCount(final JQMLFilterableListViewModel<Roles> model) {
		return model.getModel().getRootValue("visibleSelectionCount").map(v -> v.asInteger(0)).orElse(0).intValue();
	}

	@Test
	public void selectionCountsReflectFilterState() {
		// Select a row, then filter it out of view. selectionCount is the ACTUAL selection (stays 1 across the filter);
		// visibleSelectionCount drops to 0 while it is hidden and returns to 1 when the filter clears.
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.SINGLE);
		model.setValues(ImmutableList.of("Alpha", "Beta", "Bravo"));

		model.select(0); // Alpha
		assertEquals(1, selectionCount(model));
		assertEquals(1, visibleSelectionCount(model));

		model.setFilterText("b"); // Alpha hidden; the actual selection is unchanged, but nothing visible is selected
		assertEquals(1, selectionCount(model));
		assertEquals(0, visibleSelectionCount(model));

		model.clearFilter(); // Alpha reappears, still selected
		assertEquals(1, selectionCount(model));
		assertEquals(1, visibleSelectionCount(model));
	}

	@Test
	public void filterTextRootValueTracksModelFilterText() {
		// The current filter text is published as a root value so the paired QML can keep its filter field in sync
		// when the filter is changed programmatically (setFilterText/clearFilter).
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.SINGLE);
		model.setValues(ImmutableList.of("Alpha", "Beta"));
		assertEquals("", model.getModel().getRootValue("filterText").map(v -> v.asString("")).orElse(""));

		model.setFilterText("b");
		assertEquals("b", model.getModel().getRootValue("filterText").map(v -> v.asString("")).orElse(""));

		model.clearFilter();
		assertEquals("", model.getModel().getRootValue("filterText").map(v -> v.asString("")).orElse(""));
	}

	private static int rootInt(final JQMLFilterableListViewModel<Roles> model, final String key) {
		return model.getModel().getRootValue(key).map(v -> v.asInteger(0)).orElse(0).intValue();
	}

	@Test
	public void selectionCountRootValueIsActualCountAndSurvivesFilter() {
		// selectionCount is the ACTUAL (full) selection count and overrides the inner view model's visible count, so a
		// QML label bound to it reflects everything selected including rows hidden by the filter; visibleSelectionCount
		// tracks just the visible subset.
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setValues(ImmutableList.of("Alpha", "Beta", "Bravo"));
		assertEquals(0, rootInt(model, "selectionCount"));
		assertEquals(0, rootInt(model, "visibleSelectionCount"));

		model.selectById(new JVariant("Alpha"));
		model.selectById(new JVariant("Beta"));
		assertEquals(2, rootInt(model, "selectionCount"));
		assertEquals(2, rootInt(model, "visibleSelectionCount"));

		// Filter Alpha out of view: selectionCount stays 2 (actual), visibleSelectionCount drops to 1 (only Beta shows).
		model.setFilterText("bet");
		assertEquals(2, rootInt(model, "selectionCount"));
		assertEquals(1, rootInt(model, "visibleSelectionCount"));

		model.clearFilter();
		assertEquals(2, rootInt(model, "selectionCount"));
		assertEquals(2, rootInt(model, "visibleSelectionCount"));
	}

	@Test
	public void filterHidesAndShowsRows() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.SINGLE);
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta"), row("Bravo")));

		assertEquals(ImmutableList.of("Alpha", "Beta", "Bravo"), visibleNames(model));

		model.setFilterText("b");
		assertEquals(ImmutableList.of("Beta", "Bravo"), visibleNames(model));

		model.setFilterText("zzz");
		assertEquals(ImmutableList.of(), visibleNames(model));

		model.clearFilter();
		assertEquals(ImmutableList.of("Alpha", "Beta", "Bravo"), visibleNames(model));
	}

	@Test
	public void setValuesPopulatesSingleRoleRowsAndFilters() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.SINGLE);
		model.setValues(ImmutableList.of("Alpha", "Beta", "Bravo"));

		assertEquals(ImmutableList.of("Alpha", "Beta", "Bravo"), visibleNames(model));

		// Behaves identically to setContents: filter + selection-by-value still work.
		model.select(0); // Alpha
		model.setFilterText("b");
		assertEquals(ImmutableList.of("Beta", "Bravo"), visibleNames(model));
		assertEquals(ImmutableList.of("Alpha"), selectedIdStrings(model));

		model.clearFilter();
		assertEquals(ImmutableList.of("Alpha"), visibleSelectedNames(model));
	}

	@Test
	public void wildcardFilterMatches() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.SINGLE);
		model.setContents(ImmutableList.of(row("DEP_RWY"), row("ARR_RWY"), row("Callsign")));

		model.setFilterText("dep*rwy");
		assertEquals(ImmutableList.of("DEP_RWY"), visibleNames(model));

		// Case-insensitive substring.
		model.setFilterText("rwy");
		assertEquals(ImmutableList.of("DEP_RWY", "ARR_RWY"), visibleNames(model));
	}

	@Test
	public void wildcardPredicateEdgeCases() {
		// The predicate is static and needs no application, but cleanup() deletes one, so create it.
		JQMLApplication.create(new String[0], new NullEventFactory<>());

		// '*' anywhere, repeated, or alone is a wildcard.
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("*rwy").test("DEP_RWY"));
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("dep*").test("DEP_RWY"));
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("dep**rwy").test("DEP_RWY"));
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("*").test("anything"));
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("*").test(""));
		assertFalse(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("arr*dep").test("DEP_RWY"));

		// Every other character, including regex metacharacters, is literal.
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("a.b").test("xa.bx"));
		assertFalse(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("a.b").test("axb"));
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("f(x)").test("f(x)"));
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("c:\\dir").test("c:\\dir\\file"));
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("a\\E*b").test("a\\Ezzb"));

		// Blank or null text matches everything.
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate("  ").test("x"));
		assertTrue(JQMLFilterableListViewModel.buildSubstringWildcardPredicate(null).test("x"));
	}

	@Test
	public void filteringSelectedRowOutOfViewFiresOneConsolidatedEventByDefault() {
		// Pattern-A (default): selection drives a display. Filtering the selected row out of view must notify the
		// listener exactly once so the display can clear.
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.SINGLE);
		model.setValues(ImmutableList.of("Alpha", "Beta", "Bravo"));
		final int[] fireCount = {0};
		final int[] visibleSelectedAtLastFire = {-1};
		model.registerSelectionListener((changed, indices, selected) -> {
			fireCount[0]++;
			visibleSelectedAtLastFire[0] = selected.size();
		});

		model.select(0); // Alpha selected via the view -> one user-driven fire
		assertEquals(1, fireCount[0]);

		// Filter so Alpha is hidden -> visible selection goes from [Alpha] to [] -> exactly one consolidated fire.
		model.setFilterText("b");
		assertEquals(2, fireCount[0]);
		assertEquals(0, visibleSelectedAtLastFire[0]);

		// Backing selection is preserved (Alpha still tracked, reappears when shown).
		model.clearFilter();
		assertEquals(ImmutableList.of("Alpha"), visibleSelectedNames(model));
	}

	@Test
	public void filteringDoesNotFireWhenNotifyOnVisibleSelectionChangeDisabled() {
		// Pattern-B: selection IS the adaptation. With notify-on-visible-change disabled, a pure filter fires nothing.
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setNotifyOnVisibleSelectionChange(false);
		model.setValues(ImmutableList.of("Alpha", "Beta", "Bravo"));
		final int[] fireCount = {0};
		model.registerSelectionListener((changed, indices, selected) -> fireCount[0]++);

		model.selectById(new JVariant("Alpha")); // programmatic, suppressed during applyFilterInternal -> no fire
		assertEquals(0, fireCount[0]);

		model.setFilterText("b"); // Alpha filtered out -> still no fire
		assertEquals(0, fireCount[0]);
		// But the selection is preserved in backing space.
		assertEquals(ImmutableList.of("Alpha"), selectedIdStrings(model));
	}

	@Test
	public void multipleSelectionsBothStayVisibleAndSelectedAfterFilter() {
		// Repro: two selected rows both still match the filter (both stay visible). Neither should lose selection.
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setValues(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW", "OTHER"));

		model.selectById(new JVariant("MESSAGE_PLACARD"));
		model.selectById(new JVariant("MESSAGE_PLACARD_NARROW"));
		assertEquals(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW"), selectedIdStrings(model));

		// Filter to "M" — both MESSAGE_* rows remain visible; OTHER is hidden.
		model.setFilterText("M");
		assertEquals(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW"), visibleNames(model));
		assertEquals(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW"), selectedIdStrings(model));
		assertEquals(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW"), visibleSelectedNames(model));
	}

	@Test
	public void multipleSelectionWithSomeFilteredOutKeepsVisibleOnesSelected() {
		// Real-world repro (handwriting formats): many rows, several selected, some selected rows get filtered OUT
		// while others stay visible. The still-visible selected rows must remain selected.
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setValues(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW", "APPROACH", "DEPARTURE",
				"ENROUTE", "MISC"));

		model.selectById(new JVariant("MESSAGE_PLACARD"));
		model.selectById(new JVariant("MESSAGE_PLACARD_NARROW"));
		model.selectById(new JVariant("APPROACH"));
		model.selectById(new JVariant("DEPARTURE"));

		// Filter to "M": MESSAGE_PLACARD, MESSAGE_PLACARD_NARROW, MISC visible; APPROACH, DEPARTURE hidden.
		model.setFilterText("M");
		assertEquals(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW", "MISC"), visibleNames(model));
		// Both visible MESSAGE_* stay selected; hidden APPROACH/DEPARTURE stay tracked; MISC not selected.
		assertEquals(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW"), visibleSelectedNames(model));
		assertEquals(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW", "APPROACH", "DEPARTURE"),
				selectedIdStrings(model));
	}

	@Test
	public void filterWithAppSelectionListenerThatReadsSelectionStaysConsistent() {
		// Mirrors the app: a selection listener that, on every change, reads getSelectedValues (as the handwriting
		// ApplyHandwritingPropertiesEvent handler does). Filter-driven churn must not corrupt the tracked selection.
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setValues(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW", "APPROACH", "DEPARTURE", "MISC"));
		model.registerSelectionListener((changed, indices, selected) -> {
			// Read selection the way the app does; just observing must not change anything.
			model.getSelectedValues(Roles.name);
		});

		model.selectById(new JVariant("MESSAGE_PLACARD"));
		model.selectById(new JVariant("MESSAGE_PLACARD_NARROW"));
		model.selectById(new JVariant("APPROACH"));

		model.setFilterText("M");
		assertEquals(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW"), visibleSelectedNames(model));
		assertEquals(ImmutableList.of("MESSAGE_PLACARD", "MESSAGE_PLACARD_NARROW", "APPROACH"),
				selectedIdStrings(model));
	}

	@Test
	public void selectionSurvivesBeingFilteredOut() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta"), row("Bravo")));

		// Select Alpha (index 0) and Beta (index 1) via the view (as QML would).
		model.select(0);
		model.select(1);
		assertEquals(ImmutableList.of("Alpha", "Beta"), selectedIdStrings(model));

		// Filter to only B* — Alpha is hidden but must stay tracked as selected.
		model.setFilterText("b");
		assertEquals(ImmutableList.of("Beta", "Bravo"), visibleNames(model));
		assertEquals(ImmutableList.of("Alpha", "Beta"), selectedIdStrings(model));
		assertEquals(ImmutableList.of("Beta"), visibleSelectedNames(model));

		// Clear filter — Alpha reappears and is still selected.
		model.clearFilter();
		assertEquals(ImmutableList.of("Alpha", "Beta"), visibleSelectedNames(model));
	}

	@Test
	public void selectingWhileFilteredKeepsHiddenSelections() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta"), row("Bravo")));

		model.select(0); // Alpha
		model.setFilterText("b"); // hides Alpha; view = [Beta, Bravo]

		model.select(1); // Bravo (visible index 1)
		assertEquals(ImmutableList.of("Alpha", "Bravo"), selectedIdStrings(model));

		model.clearFilter();
		assertEquals(ImmutableList.of("Alpha", "Bravo"), visibleSelectedNames(model));
	}

	@Test
	public void deselectingVisibleRowClearsItButKeepsHidden() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta"), row("Bravo")));

		model.select(0); // Alpha
		model.select(1); // Beta
		model.setFilterText("b"); // hides Alpha; Beta+Bravo visible, Beta selected

		model.deselect(0); // deselect Beta (visible index 0)
		assertEquals(ImmutableList.of("Alpha"), selectedIdStrings(model));

		model.clearFilter();
		assertEquals(ImmutableList.of("Alpha"), visibleSelectedNames(model));
	}

	@Test
	public void singleSelectReplacesSelection() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.SINGLE);
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta"), row("Bravo")));

		model.select(0); // Alpha
		assertEquals(ImmutableList.of("Alpha"), selectedIdStrings(model));

		model.select(2); // Bravo replaces Alpha
		assertEquals(ImmutableList.of("Bravo"), selectedIdStrings(model));

		// Even across a filter, single-select stays single.
		model.setFilterText("a"); // Alpha, Bravo visible (both contain 'a'); Beta hidden
		model.select(0); // Alpha
		assertEquals(ImmutableList.of("Alpha"), selectedIdStrings(model));
	}

	@Test
	public void singleSelectDoesNotResurrectHiddenPriorSelection() {
		// Repro: select A; filter so only B shows; select B (must drop the now-hidden A); clearing/re-applying the
		// filter must NOT resurrect A as selected. Single-select = exactly one selection anywhere.
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.SINGLE);
		model.setContents(ImmutableList.of(row("LOCAL_OVERFLIGHT_OBJECT"), row("LOCAL_DEPARTURE_OBJECT")));

		model.select(0); // LOCAL_OVERFLIGHT_OBJECT
		assertEquals(ImmutableList.of("LOCAL_OVERFLIGHT_OBJECT"), selectedIdStrings(model));

		model.setFilterText("LOCAL_D"); // only LOCAL_DEPARTURE_OBJECT visible; OVERFLIGHT hidden
		assertEquals(ImmutableList.of("LOCAL_DEPARTURE_OBJECT"), visibleNames(model));
		model.select(0); // select the visible LOCAL_DEPARTURE_OBJECT
		// Single-select: OVERFLIGHT must be dropped, not kept as a hidden selection.
		assertEquals(ImmutableList.of("LOCAL_DEPARTURE_OBJECT"), selectedIdStrings(model));

		// Remove the "D" -> both visible again; only DEPARTURE is selected, OVERFLIGHT is NOT.
		model.setFilterText("LOCAL_");
		assertEquals(ImmutableList.of("LOCAL_OVERFLIGHT_OBJECT", "LOCAL_DEPARTURE_OBJECT"), visibleNames(model));
		assertEquals(ImmutableList.of("LOCAL_DEPARTURE_OBJECT"), visibleSelectedNames(model));

		// Re-apply "LOCAL_D": DEPARTURE still the only selection.
		model.setFilterText("LOCAL_D");
		assertEquals(ImmutableList.of("LOCAL_DEPARTURE_OBJECT"), selectedIdStrings(model));
	}

	@Test
	public void selectByIdSelectsHiddenRow() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta"), row("Bravo")));
		model.setFilterText("b"); // Alpha hidden

		model.selectById(new JVariant("Alpha")); // select a hidden row by id
		assertEquals(ImmutableList.of("Alpha"), selectedIdStrings(model));
		// Not visible, so nothing selected in the view yet.
		assertEquals(ImmutableList.of(), visibleSelectedNames(model));

		model.clearFilter();
		assertEquals(ImmutableList.of("Alpha"), visibleSelectedNames(model));
	}

	@Test
	public void selectByIdIgnoresIdNotInBackingList() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta")));

		// An id with no backing row is rejected: the model never holds a "selected" id that is not in the list.
		model.selectById(new JVariant("Ghost"));
		assertEquals(ImmutableList.of(), selectedIdStrings(model));

		// A row that exists but is filtered out is still selectable (contrast with the not-in-list case above).
		model.setFilterText("alp"); // Beta hidden
		model.selectById(new JVariant("Beta"));
		assertEquals(ImmutableList.of("Beta"), selectedIdStrings(model));

		// Once dropped from the backing list, re-selecting the gone id is a no-op.
		model.clearFilter();
		model.setContents(ImmutableList.of(row("Alpha")));
		assertEquals(ImmutableList.of(), selectedIdStrings(model));
		model.selectById(new JVariant("Beta"));
		assertEquals(ImmutableList.of(), selectedIdStrings(model));
	}

	@Test
	public void getSelectedValuesIncludesHidden() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta")));
		model.select(0);
		model.select(1);
		model.setFilterText("alp"); // only Alpha visible

		final ImmutableList<String> values = model.getSelectedValues(Roles.name).stream().map(v -> v.asString(""))
				.collect(ImmutableList.toImmutableList());
		assertEquals(ImmutableList.of("Alpha", "Beta"), values);
	}

	@Test
	public void filterChangedEventAppliesFilterForMatchingModelName() {
		final JQMLApplication<Object> app = JQMLApplication.create(new String[0], new NullEventFactory<>());
		final JQMLFilterableListViewModel<Roles> model = app.getModelFactory().createFilterableListViewModel(
				"list_view", Roles.class, SelectionMode.SINGLE, PutMode.RETURN_PREVIOUS_VALUE, Roles.name,
				ImmutableList.of(Roles.name));
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta"), row("Bravo")));

		// A ListFilterChangedEvent for this model (as JFilterableListView.qml fires) applies the filter without
		// any app-side invokable relay.
		app.getEventDispatcher().submitBuiltin(new ListFilterChangedEvent("list_view", "b"));
		assertEquals(ImmutableList.of("Beta", "Bravo"), visibleNames(model));
		assertEquals("b", model.getFilterText());

		// An event targeting a different model name is ignored.
		app.getEventDispatcher().submitBuiltin(new ListFilterChangedEvent("some_other_model", "zzz"));
		assertEquals(ImmutableList.of("Beta", "Bravo"), visibleNames(model));
		assertEquals("b", model.getFilterText());
	}

	@Test
	public void reloadContentsDropsSelectionForRemovedIds() {
		final JQMLFilterableListViewModel<Roles> model = newModel(SelectionMode.MULTIPLE);
		model.setContents(ImmutableList.of(row("Alpha"), row("Beta")));
		model.select(0); // Alpha
		model.select(1); // Beta

		// Reload with Alpha gone.
		model.setContents(ImmutableList.of(row("Beta"), row("Bravo")));
		assertEquals(ImmutableList.of("Beta"), selectedIdStrings(model));
	}
}
