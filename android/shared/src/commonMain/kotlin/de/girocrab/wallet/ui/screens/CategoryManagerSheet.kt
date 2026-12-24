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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import de.girocrab.wallet.ui.components.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.girocrab.wallet.core.Category
import de.girocrab.wallet.core.CategoryRole
import de.girocrab.wallet.model.WalletCategoryCatalog
import de.girocrab.wallet.ui.components.categoryIcon
import de.girocrab.wallet.ui.components.parseHexColor
import de.girocrab.wallet.ui.theme.WalletAmber
import de.girocrab.wallet.ui.theme.WalletEmerald
import de.girocrab.wallet.ui.theme.WalletExpenseRed
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryManagerSheet(
    categories: List<Category>,
    snackbarMessage: String? = null,
    onClearSnackbar: () -> Unit = {},
    onDismiss: () -> Unit,
    onAutoFixImported: () -> Unit,
    onAutoCategorize: (onDone: (String) -> Unit) -> Unit = { it("Done") },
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
        WalletCategoryCatalog.all.map { it.name.lowercase() }.toSet()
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
            else parent.editName.lowercase().contains(q) ||
                subsByParent[parent.id].orEmpty().any { it.editName.lowercase().contains(q) }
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(dialogSnackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Manage Categories", fontWeight = FontWeight.Bold)
                            Text(
                                text = "Tap any category to merge, move, rename, or delete",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        TextButton(onClick = onAutoFixImported) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Auto-fix", fontWeight = FontWeight.SemiBold)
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
                        placeholder = { Text("Search categories...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (search.isNotEmpty()) {
                                IconButton(onClick = { search = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear")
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
                                    text = if (autoCategorizing) "Auto-categorizing…" else "Auto-categorize uncategorized records",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WalletEmerald,
                                )
                                Text(
                                    text = lastAutoCategorizeResult
                                        ?: "Matches IBANs, past payees & merchant keywords locally (left unconfirmed)",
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
                            colors = CardDefaults.cardColors(containerColor = WalletAmber.copy(alpha = 0.14f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Extra / Imported Top-Level (${extraTopLevel.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = WalletAmber,
                                )
                                Text(
                                    text = "Tap one to merge it into an existing category or move it under a parent.",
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

                item(key = "header_std") {
                    Text(
                        text = "Categories (${standardTopLevel.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }

                items(standardTopLevel, key = { it.id }) { parent ->
                    val subs = subsByParent[parent.id].orEmpty().filter { sub ->
                        val q = search.trim().lowercase()
                        q.isEmpty() || sub.editName.lowercase().contains(q) || parent.editName.lowercase().contains(q)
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
                    text = cat.path.ifBlank { cat.editName.ifBlank { cat.name } },
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${cat.transactionCount} transaction${if (cat.transactionCount == 1u) "" else "s"} in current period",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            mergingSource = cat
                            activeCategory = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = WalletEmerald),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.CallMerge, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Merge into existing category…", fontWeight = FontWeight.SemiBold)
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
                        Text("Move under parent…")
                    }
                    OutlinedButton(
                        onClick = {
                            renamingCategory = cat
                            activeCategory = null
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Rename")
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
                        Text("Delete category")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeCategory = null }) { Text("Close") }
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
            title = "Merge \"${source.editName.ifBlank { source.name }}\" into…",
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
            title = "Move \"${cat.editName.ifBlank { cat.name }}\" under…",
            parentsOnly = false,
            topLevelOptionLabel = if (cat.parentId != null) "Top-level (no parent)" else null,
            onDismiss = { movingCategory = null },
            onSelect = { newParentId ->
                onMoveCategoryUnder(cat.id, newParentId)
                movingCategory = null
            },
        )
    }

    // Rename Dialog
    renamingCategory?.let { cat ->
        var newName by remember(cat.id) { mutableStateOf(cat.editName.ifBlank { cat.name }) }
        AlertDialog(
            onDismissRequest = { renamingCategory = null },
            title = { Text("Rename Category", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Category name") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                )
            },
            dismissButton = { TextButton(onClick = { renamingCategory = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameCategory(cat.id, newName)
                        renamingCategory = null
                    },
                    enabled = newName.isNotBlank(),
                ) { Text("Save") }
            },
        )
    }

    // Delete Confirmation Dialog
    deletingCategory?.let { cat ->
        AlertDialog(
            onDismissRequest = { deletingCategory = null },
            title = { Text("Delete \"${cat.editName}\"?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Any transactions using this category will become Uncategorized. Use \"Merge into existing category\" instead if you want to keep them categorized.",
                )
            },
            dismissButton = { TextButton(onClick = { deletingCategory = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCategory(cat.id)
                        deletingCategory = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text("Delete") }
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
            sub.editName.lowercase().contains(search) ||
            collectCategorySubtreeIds(sub.id, subsByParent).any { cid ->
                subsByParent.values.flatten().firstOrNull { it.id == cid }?.editName?.lowercase()?.contains(search) == true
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
                    text = sub.editName.ifBlank { sub.name },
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
                text = category.editName.ifBlank { category.name },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subCount > 0 || category.transactionCount > 0u) {
                Text(
                    text = buildList {
                        if (subCount > 0) add("$subCount sub")
                        if (category.transactionCount > 0u) add("${category.transactionCount} rec")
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
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Manage Labels & Tags", fontWeight = FontWeight.Bold)
                            Text(
                                text = "Archive old labels to hide them from pickers",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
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
                            placeholder = { Text("New label name...") },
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
                        ) { Text("Add") }
                    }
                }

                item(key = "hdr_active") {
                    Text(
                        text = "Active Labels (${activeTags.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (activeTags.isEmpty()) {
                    item(key = "empty_active") {
                        Text(
                            text = "No active labels yet.",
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
                                    Text("Archive")
                                }
                                IconButton(
                                    onClick = { deletingTag = tag },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = WalletExpenseRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                if (archivedTags.isNotEmpty()) {
                    item(key = "hdr_archived") {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Archived Labels (${archivedTags.size})",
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
                                    Text("Restore", color = WalletEmerald, fontWeight = FontWeight.SemiBold)
                                }
                                IconButton(
                                    onClick = { deletingTag = tag },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = WalletExpenseRed, modifier = Modifier.size(18.dp))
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
            title = { Text("Delete \"${tag.name}\"?", fontWeight = FontWeight.Bold) },
            text = {
                Text("This permanently removes the label from all records. Use Archive instead to keep it on past records while hiding it from pickers.")
            },
            dismissButton = { TextButton(onClick = { deletingTag = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTag(tag.id)
                        deletingTag = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WalletExpenseRed),
                ) { Text("Delete", fontWeight = FontWeight.Bold) }
            },
        )
    }

    renamingTag?.let { tag ->
        var text by remember(tag.id) { mutableStateOf(tag.name) }
        AlertDialog(
            onDismissRequest = { renamingTag = null },
            title = { Text("Rename Label", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Label name") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                )
            },
            dismissButton = { TextButton(onClick = { renamingTag = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameTag(tag.id, text)
                        renamingTag = null
                    },
                    enabled = text.isNotBlank(),
                ) { Text("Save") }
            },
        )
    }
}
