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
package com.github.sdankbar.qml.testing.models;

import java.io.File;
import java.time.Duration;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.github.sdankbar.qml.JQMLApplication;
import com.github.sdankbar.qml.JQMLModelFactory;
import com.github.sdankbar.qml.JVariant;
import com.github.sdankbar.qml.QtThread;
import com.github.sdankbar.qml.exceptions.QMLException;
import com.github.sdankbar.qml.models.AbstractJQMLMapModel.PutMode;
import com.github.sdankbar.qml.models.JQMLMapPool;
import com.github.sdankbar.qml.models.flat_tree.JQMLFlatTreeModel;
import com.github.sdankbar.qml.models.list.JQMLFilterableListViewModel;
import com.github.sdankbar.qml.models.list.JQMLListModel;
import com.github.sdankbar.qml.models.list.JQMLListViewModel;
import com.github.sdankbar.qml.models.list.JQMLListViewModel.SelectionMode;
import com.github.sdankbar.qml.models.list.JQMLXYSeriesModel;
import com.github.sdankbar.qml.models.singleton.JQMLConstantsModel;
import com.github.sdankbar.qml.models.singleton.JQMLSingletonModel;
import com.github.sdankbar.qml.models.table.JQMLTableModel;
import com.github.sdankbar.qml.models.table.JQMLTableModelImpl;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableSet;

public class MockJQMLModelFactory implements JQMLModelFactory {

	private final Map<String, JQMLSingletonModel<?>> singletonModels = new HashMap<>();
	private final Map<String, JQMLListModel<?>> listModels = new HashMap<>();
	private final Map<String, JQMLListViewModel<?>> listViewModels = new HashMap<>();
	private final Map<String, JQMLFilterableListViewModel<?>> filterableListViewModels = new HashMap<>();
	private final Map<String, JQMLTableModel<?>> tableModels = new HashMap<>();
	private final Set<String> modelNames = new HashSet<>();

	private final JQMLApplication<?> app;

	public MockJQMLModelFactory(final JQMLApplication<?> app) {
		this.app = Objects.requireNonNull(app, "app is null");
	}

	private void checkModelName(final String name) {
		if (!modelNames.add(Objects.requireNonNull(name, "name is null"))) {
			throw new QMLException("Model with name [" + name + "] already exists");
		}
	}

	@Override
	public <K extends Enum<K>> JQMLFlatTreeModel<K> createFlatTreeModel(final String name, final Class<K> enumClass,
			final PutMode putMode) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public <K> JQMLFlatTreeModel<K> createFlatTreeModel(final String name, final Set<K> keys, final PutMode putMode) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public <K extends Enum<K>> JQMLListModel<K> createListModel(final String name, final Class<K> enumClass,
			final PutMode putMode) {
		checkModelName(name);
		final JQMLListModel<K> temp = new MockJQMLListModel<>(name);
		listModels.put(name, temp);
		return temp;
	}

	@Override
	public <K> JQMLListModel<K> createListModel(final String name, final Set<K> keys, final PutMode putMode) {
		checkModelName(name);
		final JQMLListModel<K> temp = new MockJQMLListModel<>(name);
		listModels.put(name, temp);
		return temp;
	}

	@Override
	public <K extends Enum<K>> JQMLMapPool<K> createPool(final String name, final Class<K> enumClass,
			final ImmutableMap<K, JVariant> initialValues, final PutMode putMode) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public <K> JQMLMapPool<K> createPool(final String name, final Set<K> keys,
			final ImmutableMap<K, JVariant> initialValues, final PutMode putMode) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public <K extends Enum<K>> JQMLSingletonModel<K> createSingletonModel(final String name, final Class<K> enumClass,
			final PutMode putMode) {
		checkModelName(name);
		final JQMLSingletonModel<K> temp = new MockJQMLSingletonModel<>(name);
		singletonModels.put(name, temp);
		return temp;
	}

	@Override
	public <K> JQMLSingletonModel<K> createSingletonModel(final String name, final Set<K> keys, final PutMode putMode) {
		checkModelName(name);
		final JQMLSingletonModel<K> temp = new MockJQMLSingletonModel<>(name);
		singletonModels.put(name, temp);
		return temp;
	}

	@Override
	public JQMLXYSeriesModel createXYSeriesModel(final String name) {
		// TODO Auto-generated method stub
		return null;
	}

	@SuppressWarnings("unchecked")
	@Override
	public <K> Optional<JQMLListModel<K>> getListModel(final String name) {
		return Optional.ofNullable((JQMLListModel<K>) listModels.get(name));
	}

	@SuppressWarnings("unchecked")
	@Override
	public <K> Optional<JQMLSingletonModel<K>> getSingletonModel(final String name) {
		return Optional.ofNullable((JQMLSingletonModel<K>) singletonModels.get(name));
	}

	@Override
	@SuppressWarnings("unchecked")
	public <K> Optional<JQMLListViewModel<K>> getListViewModel(final String name) {
		return Optional.ofNullable((JQMLListViewModel<K>) listViewModels.get(name));
	}

	/**
	 * Returns the filterable list view model registered under the given name, letting tests drive the filter
	 * (setFilterText/clearFilter) the same way the paired JFilterableListView QML would at runtime.
	 *
	 * @param name The model name.
	 * @param <K>  The role key type.
	 * @return The filterable model, or empty if none was created under that name.
	 */
	@SuppressWarnings("unchecked")
	public <K> Optional<JQMLFilterableListViewModel<K>> getFilterableListViewModel(final String name) {
		return Optional.ofNullable((JQMLFilterableListViewModel<K>) filterableListViewModels.get(name));
	}

	void reset() {
		singletonModels.clear();
		listModels.clear();
		listViewModels.clear();
		filterableListViewModels.clear();
		modelNames.clear();
	}

	@Override
	@QtThread()
	public <K extends Enum<K>> JQMLListViewModel<K> createListViewModel(final String modelName, final Class<K> keyClass,
			final SelectionMode mode, final PutMode putMode) {
		final ImmutableSet<K> userKeys = ImmutableSet.copyOf(EnumSet.allOf(keyClass));
		final JQMLListViewModel<K> model = new JQMLListViewModel<>(modelName, userKeys, app, mode, putMode);
		listViewModels.put(modelName, model);
		return model;
	}

	@Override
	@QtThread()
	public <K> JQMLListViewModel<K> createListViewModel(final String modelName, final ImmutableSet<K> keySet,
			final SelectionMode mode, final PutMode putMode) {
		final JQMLListViewModel<K> model = new JQMLListViewModel<>(modelName, keySet, app, mode, putMode);
		listViewModels.put(modelName, model);
		return model;
	}

	@Override
	@QtThread()
	public <K extends Enum<K>> JQMLFilterableListViewModel<K> createFilterableListViewModel(final String modelName,
			final Class<K> keyClass, final SelectionMode mode, final PutMode putMode, final K idKey,
			final Collection<K> matchKeys) {
		final ImmutableSet<K> userKeys = ImmutableSet.copyOf(EnumSet.allOf(keyClass));
		return createFilterableListViewModel(modelName, userKeys, mode, putMode, idKey, matchKeys);
	}

	@Override
	@QtThread()
	public <K> JQMLFilterableListViewModel<K> createFilterableListViewModel(final String modelName,
			final ImmutableSet<K> keySet, final SelectionMode mode, final PutMode putMode, final K idKey,
			final Collection<K> matchKeys) {
		// The wrapper creates its inner view model through this factory, so getListViewModel(name) resolves it. Also
		// retain the wrapper so getFilterableListViewModel(name) can drive the filter in tests.
		final JQMLFilterableListViewModel<K> model =
				new JQMLFilterableListViewModel<>(modelName, keySet, app, mode, putMode, idKey, matchKeys);
		filterableListViewModels.put(modelName, model);
		return model;
	}

	@Override
	public void enablePersistence(final Duration writeDelay, final File persistenceDirectory) {
		// TODO Auto-generated method stub
	}

	@Override
	public void enableAutoPersistenceForModel(final JQMLSingletonModel<?> model) {
		// TODO Auto-generated method stub
	}

	@Override
	public void enableAutoPersistenceForModel(final JQMLListModel<?> model) {
		// TODO Auto-generated method stub
	}

	@Override
	public boolean restoreModel(final JQMLSingletonModel<?> model) {
		return false;
	}

	@Override
	public boolean restoreModel(final JQMLListModel<?> model) {
		return false;
	}

	@Override
	public void persistModel(final JQMLSingletonModel<?> model) {
		// TODO Auto-generated method stub
	}

	@Override
	public void persistModel(final JQMLListModel<?> model) {
		// TODO Auto-generated method stub
	}

	@Override
	public <K extends Enum<K>> JQMLTableModel<K> createTableModel(final String name, final Class<K> enumClass,
			final PutMode putMode) {
		final ImmutableSet<K> userKeys = ImmutableSet.copyOf(EnumSet.allOf(enumClass));
		final JQMLTableModelImpl<K> model = new JQMLTableModelImpl<>(name, userKeys, app, putMode);
		tableModels.put(name, model);
		return model;
	}

	@Override
	public <K> JQMLTableModel<K> createTableModel(final String modelName, final ImmutableSet<K> keySet,
			final SelectionMode mode, final PutMode putMode) {
		final JQMLTableModelImpl<K> model = new JQMLTableModelImpl<>(modelName, keySet, app, putMode);
		tableModels.put(modelName, model);
		return model;
	}

	@Override
	public void enableAutoPersistenceForModel(final JQMLTableModel<?> model) {
		// TODO Auto-generated method stub

	}

	@Override
	public void persistModel(final JQMLTableModel<?> model) {
		// TODO Auto-generated method stub

	}

	@Override
	public boolean restoreModel(final JQMLTableModel<?> model) {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public void flushPersistence() {
		// TODO Auto-generated method stub
	}

	@Override
	public void enableAutoPersistenceForModel(final JQMLListModel<?> model,
			final ImmutableSet<String> rootKeysToPersist) {
		// TODO Auto-generated method stub

	}

	@Override
	public void enableAutoPersistenceForModel(final JQMLTableModel<?> model,
			final ImmutableSet<String> rootKeysToPersist) {
		// TODO Auto-generated method stub

	}

	@Override
	public void persistModel(final JQMLListModel<?> model, final ImmutableSet<String> rootKeysToPersist) {
		// TODO Auto-generated method stub

	}

	@Override
	public void persistModel(final JQMLTableModel<?> model, final ImmutableSet<String> rootKeysToPersist) {
		// TODO Auto-generated method stub

	}

	@Override
	public boolean restoreModel(final JQMLListModel<?> model, final ImmutableSet<String> rootKeysToPersist) {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public boolean restoreModel(final JQMLTableModel<?> model, final ImmutableSet<String> rootKeysToPersist) {
		// TODO Auto-generated method stub
		return false;
	}

	@Override
	public <K> Optional<JQMLFlatTreeModel<K>> getFlatTreeModel(final String name) {
		// TODO Auto-generated method stub
		return Optional.empty();
	}

	@SuppressWarnings("unchecked")
	@Override
	public <K> Optional<JQMLTableModel<K>> getTableModel(final String name) {
		return Optional.ofNullable((JQMLTableModel<K>) tableModels.get(name));
	}

	@Override
	public JQMLConstantsModel createConstantModel(final Class<?> constant) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public JQMLConstantsModel createEnumModel(final Class<? extends Enum<?>> enumClass) {
		// TODO Auto-generated method stub
		return null;
	}

	@Override
	public <K> K createWrapperSingletonModel(final String name, final Class<K> c) {
		// TODO Auto-generated method stub
		return null;
	}

}
