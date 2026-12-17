package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.location.DetectedArea
import com.example.data.model.Creator
import com.example.data.model.CreatorCategory
import com.example.data.model.CreatorDraft
import com.example.ui.components.categoryIcon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorFormScreen(
    editingCreator: Creator?,
    prefillArea: String,
    isSubmitting: Boolean,
    isDetectingLocation: Boolean,
    onDetectAreaForForm: (onDetected: (DetectedArea) -> Unit) -> Unit,
    onLocationPermissionDenied: () -> Unit,
    onBack: () -> Unit,
    onSubmit: (CreatorDraft) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current

    var name by remember(editingCreator) { mutableStateOf(editingCreator?.name ?: "") }
    var handle by remember(editingCreator) { mutableStateOf(editingCreator?.handle ?: "") }
    var category by remember(editingCreator) {
        mutableStateOf(editingCreator?.resolvedCategory() ?: CreatorCategory.FUNNY_REELS)
    }
    var area by remember(editingCreator, prefillArea) {
        mutableStateOf(editingCreator?.area ?: prefillArea.trim())
    }
    var city by remember(editingCreator) { mutableStateOf(editingCreator?.city ?: "") }
    var state by remember(editingCreator) { mutableStateOf(editingCreator?.state ?: "") }
    var pincode by remember(editingCreator) { mutableStateOf(editingCreator?.pincode ?: "") }
    var bio by remember(editingCreator) { mutableStateOf(editingCreator?.bio ?: "") }
    var youtubeInput by remember(editingCreator) { mutableStateOf(editingCreator?.youtubeUrl ?: "") }
    var instagramInput by remember(editingCreator) { mutableStateOf(editingCreator?.instagramUrl ?: "") }
    var facebookInput by remember(editingCreator) { mutableStateOf(editingCreator?.facebookUrl ?: "") }
    var xInput by remember(editingCreator) { mutableStateOf(editingCreator?.xUrl ?: "") }
    var otherInput by remember(editingCreator) { mutableStateOf(editingCreator?.otherUrl ?: "") }

    var validationError by remember { mutableStateOf<String?>(null) }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onDetectAreaForForm { detected ->
                if (detected.area.isNotBlank()) area = detected.area
                if (detected.city.isNotBlank()) city = detected.city
                if (detected.state.isNotBlank()) state = detected.state
                if (detected.pincode.isNotBlank()) pincode = detected.pincode
            }
        } else {
            onLocationPermissionDenied()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (editingCreator == null) {
                            stringResource(R.string.form_title_add)
                        } else {
                            stringResource(R.string.form_title_edit)
                        }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("form_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.form_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 80) name = it },
                label = { Text(stringResource(R.string.label_creator_name)) },
                placeholder = { Text(stringResource(R.string.hint_creator_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_name_input")
            )

            OutlinedTextField(
                value = handle,
                onValueChange = { if (it.length <= 60) handle = it },
                label = { Text(stringResource(R.string.label_handle)) },
                placeholder = { Text(stringResource(R.string.hint_handle)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_handle_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.label_category),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CreatorCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            leadingIcon = {
                                Icon(
                                    imageVector = categoryIcon(cat),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(cat.displayName) }
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.label_area),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                FilledTonalButton(
                    onClick = {
                        val hasCoarse = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasCoarse) {
                            onDetectAreaForForm { detected ->
                                if (detected.area.isNotBlank()) area = detected.area
                                if (detected.city.isNotBlank()) city = detected.city
                                if (detected.state.isNotBlank()) state = detected.state
                                if (detected.pincode.isNotBlank()) pincode = detected.pincode
                            }
                        } else {
                            locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                    },
                    enabled = !isDetectingLocation,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (isDetectingLocation) {
                            stringResource(R.string.detecting_area)
                        } else {
                            stringResource(R.string.use_my_area)
                        }
                    )
                }
            }

            OutlinedTextField(
                value = area,
                onValueChange = { if (it.length <= 80) area = it },
                label = { Text(stringResource(R.string.label_area)) },
                placeholder = { Text(stringResource(R.string.hint_area)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_area_input")
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = city,
                    onValueChange = { if (it.length <= 80) city = it },
                    label = { Text(stringResource(R.string.label_city)) },
                    placeholder = { Text(stringResource(R.string.hint_city)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("form_city_input")
                )
                OutlinedTextField(
                    value = pincode,
                    onValueChange = { if (it.length <= 15) pincode = it },
                    label = { Text(stringResource(R.string.label_pincode)) },
                    placeholder = { Text(stringResource(R.string.hint_pincode)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.weight(0.8f)
                )
            }

            OutlinedTextField(
                value = state,
                onValueChange = { if (it.length <= 60) state = it },
                label = { Text(stringResource(R.string.label_state)) },
                placeholder = { Text(stringResource(R.string.hint_state)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = bio,
                onValueChange = { if (it.length <= 240) bio = it },
                label = { Text(stringResource(R.string.label_bio)) },
                placeholder = { Text(stringResource(R.string.hint_bio)) },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.links_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.links_section_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = youtubeInput,
                onValueChange = { if (it.length <= 300) youtubeInput = it },
                label = { Text(stringResource(R.string.label_youtube)) },
                placeholder = { Text("https://youtube.com/@channel or @channel") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_youtube_input")
            )

            OutlinedTextField(
                value = instagramInput,
                onValueChange = { if (it.length <= 300) instagramInput = it },
                label = { Text(stringResource(R.string.label_instagram)) },
                placeholder = { Text("https://instagram.com/handle or @handle") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_instagram_input")
            )

            OutlinedTextField(
                value = facebookInput,
                onValueChange = { if (it.length <= 300) facebookInput = it },
                label = { Text(stringResource(R.string.label_facebook)) },
                placeholder = { Text("https://facebook.com/page") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = xInput,
                onValueChange = { if (it.length <= 300) xInput = it },
                label = { Text(stringResource(R.string.label_x)) },
                placeholder = { Text("https://x.com/handle or @handle") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = otherInput,
                onValueChange = { if (it.length <= 300) otherInput = it },
                label = { Text(stringResource(R.string.label_other)) },
                placeholder = { Text("https://yourwebsite.com") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth()
            )

            validationError?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = {
                    val trimmedName = name.trim()
                    val trimmedArea = area.trim()
                    val trimmedCity = city.trim()
                    val hasAnyLink = listOf(
                        youtubeInput,
                        instagramInput,
                        facebookInput,
                        xInput,
                        otherInput
                    ).any { it.trim().isNotEmpty() }

                    when {
                        trimmedName.length < 2 -> {
                            validationError = "Please enter the creator or channel name (at least 2 characters)."
                        }
                        trimmedArea.length < 2 -> {
                            validationError = "Please enter the area or locality (at least 2 characters)."
                        }
                        trimmedCity.length < 2 -> {
                            validationError = "Please enter the city or district (at least 2 characters)."
                        }
                        !hasAnyLink -> {
                            validationError = "Please add at least one YouTube, Instagram, Facebook, X, or website link."
                        }
                        else -> {
                            validationError = null
                            onSubmit(
                                CreatorDraft(
                                    name = trimmedName,
                                    handle = handle.trim(),
                                    category = category,
                                    area = trimmedArea,
                                    city = trimmedCity,
                                    state = state.trim(),
                                    pincode = pincode.trim(),
                                    bio = bio.trim(),
                                    youtubeInput = youtubeInput.trim(),
                                    instagramInput = instagramInput.trim(),
                                    facebookInput = facebookInput.trim(),
                                    xInput = xInput.trim(),
                                    otherInput = otherInput.trim()
                                )
                            )
                        }
                    }
                },
                enabled = !isSubmitting,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("form_submit_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Text(
                        text = if (editingCreator == null) {
                            stringResource(R.string.save_creator_cta)
                        } else {
                            stringResource(R.string.update_creator_cta)
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
