package de.girocrab.wallet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.CategoryRole
import de.girocrab.wallet.model.CategoryCatalog
import de.girocrab.wallet.model.label
import de.girocrab.wallet.model.pathLabel
import de.girocrab.wallet.platform.tr
import de.girocrab.wallet.ui.components.FullScreenPage
import de.girocrab.wallet.ui.components.TopAppBar
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManagerSheet(
    categories: List<Category>,
    snackbarMessage: String? = null,
    onClearSnackbar: () -> Unit = {},
    onDismiss: () -> Unit,
    onAutoFixImported: () -> Unit,
    onAutoCategorize: (onDone: (String) -> Unit) -> Unit = { it(tr("Done", "Fertig")) },
    onMergeCategory: (sourceId: Long, targetId: Long) -> Unit,
    onMoveCategoryUnder: (categoryId: Long, newParentId: Long?) -> Unit,
    onRenameCategory: (categoryId: Long, newName: String) -> Unit,
    onDeleteCategory: (categoryId: Long) -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var expandedParents by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var activeCategory by remember { mutableStateOf<Category?>(null) }
    var mergingSource by remember { mutableStateOf<Category?>(null) }
    var movingCategory by remember { mutableStateOf<Category?>(null) }
    var renamingCategory by remember { mutableStateOf<Category?>(null) }
    var deletingCategory by remember { mutableStateOf<Category?>(null) }
    var autoCategorizing by remember { mutableStateOf(false) }
    var lastAutoCategorizeResult by remember { mutableStateOf<String?>(null) }
    val dialogSnackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        dialogSnackbarHostState.showSnackbar(msg)
        onClearSnackbar()
    }

    val standardParentNames = remember {
        CategoryCatalog.all.map { it.name.lowercase() }.toSet()
    }

    val visibleCats = remember(categories) {
        categories.filter {
            it.role != CategoryRole.NEUTRAL && !it.editName.equals("Transfer", ignoreCase = true)
        }
    }
    val topLevel = remember(visibleCats, search) {
        val q = search.trim().lowercase()
        val subsByParent = visibleCats.filter { it.parentId != null }.groupBy { it.parentId!! }
        visibleCats.filter { it.parentId == null }.filter { parent ->
            if (q.isEmpty()) true
            else parent.label.lowercase().contains(q) ||
                subsByParent[parent.id].orEmpty().any { it.label.lowercase().contains(q) }
        }
    }
    val subsByParent = remember(visibleCats) {
        visibleCats.filter { it.parentId != null }.groupBy { it.parentId!! }
    }

    val extraTopLevel = remember(topLevel, standardParentNames) {
        topLevel.filter { it.editName.lowercase() !in standardParentNames }
    }
    val standardTopLevel = remember(topLevel, standardParentNames) {
        topLevel.filter { it.editName.lowercase() in standardParentNames }
    }

    FullScreenPage(onBack = onDismiss) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(dialogSnackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(tr("Categories", "Kategorien"), fontWeight = FontWeight.Bold)
                            Text(
                                text = tr("Tap one to change it", "Zum Ändern antippen"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back", "Zurück"))
                        }
                    },
                    actions = {
                        TextButton(onClick = onAutoFixImported) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("Tidy up", "Aufräumen"), fontWeight = FontWeight.SemiBold)
                        }
                    },
                )
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                item(key = "search") {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(tr("Search categories", "Kategorien suchen")) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = tr("Clear", "Leeren"))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                    )
                }

                item(key = "auto_categorize") {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = WalletEmerald.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !autoCategorizing) {
                                autoCategorizing = true
                                lastAutoCategorizeResult = null
                                onAutoCategorize { msg ->
                                    autoCategorizing = false
                                    lastAutoCategorizeResult = msg
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (autoCategorizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = WalletEmerald,
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    tint = WalletEmerald,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (autoCategorizing) tr("Finding categories…", "Kategorien werden zugeordnet …") else tr("Find missing categories", "Fehlende Kategorien zuordnen"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WalletEmerald,
                                )
                                Text(
                                    text = lastAutoCategorizeResult
                                        ?: tr("For records without one. Happens on your phone.", "Für Buchungen ohne Kategorie, direkt auf deinem Handy."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                // Extra / Imported Top-Level Categories (highlighted for quick cleanup!)
                if (extraTopLevel.isNotEmpty()) {
                    item(key = "extra") {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = tr("Your own and imported (${extraTopLevel.size})", "Eigene und importierte (${extraTopLevel.size})"),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = tr("Tap one to merge or move it.", "Zum Zusammenführen oder Verschieben antippen."),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                extraTopLevel.forEachIndexed { idx, cat ->
                                    CategoryManagerRow(
                                        category = cat,
                                        subCount = subsByParent[cat.id]?.size ?: 0,
                                        isExpanded = false,
                                        showExpand = false,
                                        onToggleExpand = {},
                                        onClick = { activeCategory = cat },
                                    )
                                    if (idx < extraTopLevel.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                if (standardTopLevel.isNotEmpty()) item(key = "header_std") {
                    Text(
                        text = tr("From CashFolio (${standardTopLevel.size})", "Von CashFolio (${standardTopLevel.size})"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }

                items(standardTopLevel, key = { it.id }) { parent ->
                    val subs = subsByParent[parent.id].orEmpty().filter { sub ->
                        val q = search.trim().lowercase()
                        q.isEmpty() || sub.label.lowercase().contains(q) || parent.label.lowercase().contains(q)
                    }
                    val isExpanded = parent.id in expandedParents || search.isNotBlank()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            CategoryManagerRow(
                                category = parent,
                                subCount = subs.size,
                                isExpanded = isExpanded,
                                showExpand = subs.isNotEmpty(),
                                onToggleExpand = {
                                    expandedParents = if (isExpanded) expandedParents - parent.id else expandedParents + parent.id
                                },
                                onClick = { activeCategory = parent },
                            )
                            if (isExpanded && subs.isNotEmpty()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                                CategorySubtreeRows(
                                    parentId = parent.id,
                                    subsByParent = subsByParent,
                                    search = search.trim().lowercase(),
                                    depth = 1,
                                    onClick = { activeCategory = it },
                                )
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }

    // Action Dialog for a tapped category
    activeCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { activeCategory = null },
            title = {
                Text(
                    text = cat.pathLabel,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = tr("${cat.transactionCount} record${if (cat.transactionCount == 1u) "" else "s"} in this period", "${cat.transactionCount} ${if (cat.transactionCount == 1u) "Buchung" else "Buchungen"} in diesem Zeitraum"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            renamingCategory = cat
                            activeCategory = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = WalletEmerald),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Rename", "Umbenennen"))
                    }
                    OutlinedButton(
                        onClick = {
                            movingCategory = cat
                            activeCategory = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Move into another category", "Verschieben"))
                    }
                    OutlinedButton(
                        onClick = {
                            mergingSource = cat
                            activeCategory = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.CallMerge, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Merge into another category", "Zusammenführen"))
                    }
                    OutlinedButton(
                        onClick = {
                            deletingCategory = cat
                            activeCategory = null
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WalletExpenseRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Delete category", "Kategorie löschen"))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeCategory = null }) { Text(tr("Close", "Schließen")) }
            },
        )
    }

    // Merge Target Picker (uses the unified multi-level CategoryPickerDialog!)
    mergingSource?.let { source ->
        val excluded = remember(visibleCats, source.id) {
            collectCategorySubtreeIds(source.id, subsByParent)
        }
        val eligibleTargets = remember(visibleCats, excluded) {
            visibleCats.filter { it.id !in excluded }
        }
        CategoryPickerDialog(
            categories = eligibleTargets,
            selectedId = null,
            title = tr("Merge \"${source.label}\" into…", "„${source.label}“ zusammenführen mit …"),
            onDismiss = { mergingSource = null },
            onSelect = { targetId ->
                if (targetId != null && targetId != source.id) {
                    onMergeCategory(source.id, targetId)
                }
                mergingSource = null
            },
        )
    }

    // Move Under Parent Picker — supports moving under ANY non-descendant category (3+ levels!)
    movingCategory?.let { cat ->
        val excluded = remember(visibleCats, cat.id) {
            collectCategorySubtreeIds(cat.id, subsByParent)
        }
        val eligibleParents = remember(visibleCats, excluded) {
            visibleCats.filter { it.id !in excluded }
        }
        CategoryPickerDialog(
            categories = eligibleParents,
            selectedId = cat.parentId,
            title = tr("Move \"${cat.label}\" under…", "„${cat.label}“ verschieben nach …"),
            parentsOnly = false,
            topLevelOptionLabel = if (cat.parentId != null) tr("Top-level (no parent)", "Als Hauptkategorie") else null,
            onDismiss = { movingCategory = null },
            onSelect = { newParentId ->
                onMoveCategoryUnder(cat.id, newParentId)
                movingCategory = null
            },
        )
    }

    // Rename Dialog
    renamingCategory?.let { cat ->
        var newName by remember(cat.id) { mutableStateOf(cat.label) }
        AlertDialog(
            onDismissRequest = { renamingCategory = null },
            title = { Text(tr("Rename Category", "Kategorie umbenennen"), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(tr("Category name", "Name der Kategorie")) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                )
            },
            dismissButton = { TextButton(onClick = { renamingCategory = null }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.trim() != cat.label) onRenameCategory(cat.id, newName)
                        renamingCategory = null
                    },
                    enabled = newName.isNotBlank(),
                ) { Text(tr("Save", "Speichern")) }
            },
        )
    }

    // Delete Confirmation Dialog
    deletingCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text(tr("Delete \"${cat.label}\"?", "„${cat.label}“ löschen?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    tr("Any transactions using this category will become Uncategorized. Use \"Merge into existing category\" instead if you want to keep them categorized.", "Buchungen in dieser Kategorie haben danach keine Kategorie mehr. Wenn du sie zuordnen willst, führe die Kategorie stattdessen mit einer anderen zusammen."),
                )
            },
            dismissButton = { TextButton(onClick = { deletingCategory = null }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCategory(cat.id)
                        deletingCategory = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text(tr("Delete", "Löschen")) }
            },
        )
    }
}

private fun collectCategorySubtreeIds(
    rootId: Long,
    subsByParent: Map<Long, List<Category>>,
): Set<Long> {
    val result = mutableSetOf(rootId)
    val queue = ArrayDeque<Long>()
    queue.add(rootId)
    while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        subsByParent[cur].orEmpty().forEach { child ->
            if (result.add(child.id)) queue.add(child.id)
        }
    }
    return result
}

@Composable
private fun CategorySubtreeRows(
    parentId: Long,
    subsByParent: Map<Long, List<Category>>,
    search: String,
    depth: Int,
    onClick: (Category) -> Unit,
) {
    val children = subsByParent[parentId].orEmpty()
    children.forEach { sub ->
        val hasMatchingDesc = search.isEmpty() ||
            sub.label.lowercase().contains(search) ||
            collectCategorySubtreeIds(sub.id, subsByParent).any { cid ->
                subsByParent.values.flatten().firstOrNull { it.id == cid }?.label?.lowercase()?.contains(search) == true
            }
        if (hasMatchingDesc) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onClick(sub) }
                    .padding(start = (18 * depth + 8).dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val subColor = parseHexColor(sub.colorHex, WalletEmerald)
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(subColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = categoryIcon(sub.sfSymbol, sub.editName),
                        contentDescription = null,
                        tint = subColor,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = sub.label,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (sub.transactionCount > 0u) {
                    Text(
                        text = "${sub.transactionCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            CategorySubtreeRows(
                parentId = sub.id,
                subsByParent = subsByParent,
                search = search,
                depth = depth + 1,
                onClick = onClick,
            )
        }
    }
}

@Composable
private fun CategoryManagerRow(
    category: Category,
    subCount: Int,
    isExpanded: Boolean,
    showExpand: Boolean,
    onToggleExpand: () -> Unit,
    onClick: () -> Unit,
) {
    val c = parseHexColor(category.colorHex, WalletEmerald)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(c.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = categoryIcon(category.sfSymbol, category.editName),
                contentDescription = null,
                tint = c,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subCount > 0 || category.transactionCount > 0u) {
                Text(
                    text = buildList {
                        if (subCount > 0) add("$subCount ${if (subCount == 1) tr("subcategory", "Unterkategorie") else tr("subcategories", "Unterkategorien")}")
                        if (category.transactionCount > 0u) add("${category.transactionCount} ${if (category.transactionCount == 1u) tr("record", "Buchung") else tr("records", "Buchungen")}")
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showExpand) {
            IconButton(
                onClick = onToggleExpand,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) tr("Collapse", "Einklappen") else tr("Expand", "Ausklappen"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagManagerDialog(
    activeTags: List<de.girocrab.wallet.core.Tag>,
    archivedTags: List<de.girocrab.wallet.core.Tag>,
    onDismiss: () -> Unit,
    onCreateTag: (String) -> Unit,
    onSetTagArchived: (tagId: Long, archived: Boolean) -> Unit,
    onRenameTag: (tagId: Long, newName: String) -> Unit,
    onDeleteTag: (tagId: Long) -> Unit,
) {
    var newTagName by remember { mutableStateOf("") }
    var renamingTag by remember { mutableStateOf<de.girocrab.wallet.core.Tag?>(null) }
    var deletingTag by remember { mutableStateOf<de.girocrab.wallet.core.Tag?>(null) }

    FullScreenPage(onBack = onDismiss) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Labels", fontWeight = FontWeight.Bold)
                            Text(
                                text = tr("Archive old ones to hide them", "Alte Labels kannst du archivieren"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back", "Zurück"))
                        }
                    },
                )
            },
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                item(key = "create_tag") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = newTagName,
                            onValueChange = { newTagName = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text(tr("New label", "Neues Label")) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                        )
                        Button(
                            onClick = {
                                if (newTagName.isNotBlank()) {
                                    onCreateTag(newTagName.trim())
                                    newTagName = ""
                                }
                            },
                            enabled = newTagName.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text(tr("Add", "Hinzufügen")) }
                    }
                }

                item(key = "hdr_active") {
                    Text(
                        text = tr("Active (${activeTags.size})", "Aktiv (${activeTags.size})"),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (activeTags.isEmpty()) {
                    item(key = "empty_active") {
                        Text(
                            text = tr("No active labels yet.", "Noch keine Labels."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    items(activeTags, key = { "active_${it.id}" }) { tag ->
                        val c = parseHexColor(tag.colorHex, WalletEmerald)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { renamingTag = tag }
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(c),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = tag.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { onSetTagArchived(tag.id, true) }) {
                                    Text(tr("Archive", "Archivieren"))
                                }
                                IconButton(
                                    onClick = { deletingTag = tag },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("Delete", "Löschen"), tint = WalletExpenseRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                if (archivedTags.isNotEmpty()) {
                    item(key = "hdr_archived") {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = tr("Archived (${archivedTags.size})", "Archiviert (${archivedTags.size})"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(archivedTags, key = { "arch_${it.id}" }) { tag ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tag.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { onSetTagArchived(tag.id, false) }) {
                                    Text(tr("Restore", "Wiederherstellen"), color = WalletEmerald, fontWeight = FontWeight.SemiBold)
                                }
                                IconButton(
                                    onClick = { deletingTag = tag },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = tr("Delete", "Löschen"), tint = WalletExpenseRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deletingTag?.let { tag ->
        AlertDialog(
            onDismissRequest = { deletingTag = null },
            title = { Text(tr("Delete \"${tag.name}\"?", "„${tag.name}“ löschen?"), fontWeight = FontWeight.Bold) },
            text = {
                Text(tr("This permanently removes the label from all records. Use Archive instead to keep it on past records while hiding it from pickers.", "Das Label verschwindet von allen Buchungen. Wenn es dort bleiben soll, archiviere es stattdessen."))
            },
            dismissButton = { TextButton(onClick = { deletingTag = null }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTag(tag.id)
                        deletingTag = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text(tr("Delete", "Löschen"), fontWeight = FontWeight.Bold) }
            },
        )
    }

    renamingTag?.let { tag ->
        var text by remember(tag.id) { mutableStateOf(tag.name) }
        AlertDialog(
            onDismissRequest = { renamingTag = null },
            title = { Text(tr("Rename label", "Label umbenennen"), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(tr("Label name", "Name des Labels")) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                )
            },
            dismissButton = { TextButton(onClick = { renamingTag = null }) { Text(tr("Cancel", "Abbrechen")) } },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameTag(tag.id, text)
                        renamingTag = null
                    },
                    enabled = text.isNotBlank(),
                ) { Text(tr("Save", "Speichern")) }
            },
        )
    }
}
