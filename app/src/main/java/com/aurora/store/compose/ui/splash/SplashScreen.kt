/*
 * SPDX-FileCopyrightText: 2026 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.aurora.store.compose.ui.splash

import android.accounts.AccountManager
import android.widget.Toast
import com.aurora.Constants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aurora.store.BuildConfig
import com.aurora.store.R
import com.aurora.store.compose.composable.AuroraButton
import com.aurora.store.compose.composable.AuroraOutlinedButton
import com.aurora.store.compose.composable.AuroraTextButton
import com.aurora.store.compose.composable.InfoButton
import com.aurora.store.compose.composable.InfoEntry
import com.aurora.store.compose.composable.TooltipIconButton
import com.aurora.store.compose.composable.firstFocusOnTv
import com.aurora.store.compose.composition.LocalNetworkStatus
import com.aurora.store.compose.navigation.Destination
import com.aurora.store.data.model.AuthState
import com.aurora.store.data.model.NetworkStatus
import com.aurora.store.util.CertUtil.GOOGLE_ACCOUNT_TYPE
import com.aurora.store.util.PackageUtil
import com.aurora.store.util.Preferences
import com.aurora.store.util.TvSupport
import com.aurora.store.viewmodel.auth.AuthViewModel

@Composable
fun SplashScreen(
    viewModel: AuthViewModel = hiltViewModel(),
    deepLinkPackageName: String? = null,
    deepLinkDevId: String? = null,
    onNavigateTo: (Destination) -> Unit = {}
) {
    val context = LocalContext.current

    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val isOnline = LocalNetworkStatus.current == NetworkStatus.AVAILABLE

    // A guest has no saved account. The existing PlaySessions provider selects
    // its account-free session for this case. Never treat a failed account as a guest.
    val allowGuest = TvSupport.isTv && (authState is AuthState.Unavailable ||
        authState is AuthState.SignedOut || authState is AuthState.Failed) &&
        !viewModel.authProvider.isSignedIn
    // Only an explicit tap on Anonymous opts into a dispenser. Guest never contacts it.
    var anonymousRequested by rememberSaveable { mutableStateOf(false) }
    val hasDispenser = BuildConfig.SHOW_ANONYMOUS_LOGIN

    val canMicroGLogin = remember {
        PackageUtil.hasSupportedMicroGVariant(context) &&
            Preferences.getBoolean(context, Preferences.PREFERENCE_MICROG_AUTH, true)
    }

    // Only while the account picker is open. Once a sign-in starts, authState says so
    // (Fetching): a failure identical to the last one is no change to a StateFlow, so a
    // flag reset on a state change would leave the buttons disabled
    var isPickingAccount by remember { mutableStateOf(false) }

    val accountLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isPickingAccount = false
        val accountName = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (!accountName.isNullOrBlank()) {
            viewModel.buildMicroGAuthData(email = accountName, oldToken = null)
        }
    }

    LaunchedEffect(Unit) { viewModel.checkSession() }

    LaunchedEffect(authState) {
        when (val state = authState) {
            is AuthState.Failed -> {
                val fallback = openGuestAfterFailure(
                    TvSupport.isTv, anonymousRequested, viewModel.authProvider.isSignedIn,
                    isOnline, state.dispenserProblem
                )
                anonymousRequested = false
                if (fallback) {
                    Toast.makeText(context, R.string.soul_guest_fallback, Toast.LENGTH_LONG).show()
                    onNavigateTo(guestDestination(deepLinkPackageName, deepLinkDevId))
                }
            }
            AuthState.Valid, AuthState.SignedIn -> {
                anonymousRequested = false
                when {
                    !deepLinkDevId.isNullOrBlank() -> onNavigateTo(
                        Destination.DevProfile(deepLinkDevId)
                    )
                    !deepLinkPackageName.isNullOrBlank() -> onNavigateTo(
                        Destination.AppDetails(deepLinkPackageName)
                    )
                    else -> onNavigateTo(
                        Destination.Main(
                            Preferences.getInteger(
                                context,
                                Preferences.PREFERENCE_DEFAULT_SELECTED_TAB
                            )
                        )
                    )
                }
            }
            is AuthState.PendingAccountManager -> viewModel.buildMicroGAuthData(
                email = state.email,
                oldToken = state.token
            )
            else -> Unit
        }
    }

    LaunchedEffect(isOnline) {
        if (isOnline && authState is AuthState.Failed) {
            viewModel.retry()
        }
    }

    val isLoading = authState == AuthState.Init ||
        authState == AuthState.Available ||
        authState == AuthState.Fetching ||
        authState == AuthState.Verifying ||
        authState is AuthState.PendingAccountManager

    val showLoginButtons = authState is AuthState.Unavailable ||
        authState is AuthState.Failed ||
        authState is AuthState.SignedOut

    val failure = authState as? AuthState.Failed

    var wantsOtherAccount by rememberSaveable { mutableStateOf(false) }
    val offerRetry = failure != null && !wantsOtherAccount && viewModel.canRetrySavedSession

    LaunchedEffect(isOnline, failure) {
        val noLink = deepLinkDevId.isNullOrBlank() && deepLinkPackageName.isNullOrBlank()
        val offlineFailure = !isOnline && failure != null
        if (offlineFailure && !wantsOtherAccount && noLink && viewModel.canContinueOffline) {
            onNavigateTo(
                Destination.Main(
                    Preferences.getInteger(context, Preferences.PREFERENCE_DEFAULT_SELECTED_TAB)
                )
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                actions = {
                    TooltipIconButton(
                        painter = painterResource(R.drawable.ic_menu_settings),
                        label = stringResource(R.string.title_settings),
                        onClick = { onNavigateTo(Destination.Settings) }
                    )
                    InfoButton(
                        title = stringResource(R.string.account_login_using),
                        entries = buildList {
                            add(
                                InfoEntry(
                                    title = stringResource(R.string.account_google),
                                    text = stringResource(R.string.splash_google_desc)
                                )
                            )
                            if (TvSupport.isTv) {
                                add(InfoEntry(
                                    title = stringResource(R.string.soul_guest),
                                    text = stringResource(R.string.soul_guest_description)
                                ))
                            }
                            if (BuildConfig.SHOW_ANONYMOUS_LOGIN && hasDispenser) {
                                add(
                                    InfoEntry(
                                        title = stringResource(R.string.account_anonymous),
                                        text = stringResource(if (TvSupport.isTv) R.string.soul_anon_desc else R.string.splash_anonymous_desc)
                                    )
                                )
                            }
                        }
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        }
    ) { paddingValues ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(
                        horizontal = dimensionResource(R.dimen.spacing_xlarge),
                        vertical = dimensionResource(R.dimen.spacing_large)
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(
                    dimensionResource(R.dimen.spacing_large),
                    Alignment.CenterVertically
                )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(R.drawable.ic_logo_alt),
                        contentDescription = null,
                        modifier = Modifier.size(dimensionResource(R.dimen.icon_size_splash)),
                        contentScale = ContentScale.FillBounds
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = BuildConfig.VERSION_NAME,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val (statusText, statusColor) = when {
                    !isOnline && showLoginButtons -> stringResource(R.string.title_no_network) to
                        MaterialTheme.colorScheme.error
                    failure != null -> failure.status to MaterialTheme.colorScheme.error
                    allowGuest -> stringResource(R.string.soul_guest_tip) to MaterialTheme.colorScheme.onSurfaceVariant
                    else -> statusText(authState) to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = statusColor,
                    textAlign = TextAlign.Center
                )

                val loadingLabel = stringResource(R.string.loading)
                Column(
                    modifier = Modifier.widthIn(max = dimensionResource(R.dimen.width_sign_in)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(
                        dimensionResource(R.dimen.spacing_small)
                    )
                ) {
                    when {
                        isLoading -> CircularProgressIndicator(
                            modifier = Modifier
                                .size(dimensionResource(R.dimen.icon_size_default))
                                .semantics { contentDescription = loadingLabel },
                            strokeWidth = 2.dp
                        )

                        offerRetry -> {
                            AuroraButton(
                                modifier = Modifier.fillMaxWidth().firstFocusOnTv(),
                                enabled = isOnline,
                                onClick = { viewModel.retry() }
                            ) {
                                Text(stringResource(R.string.action_retry))
                            }
                            AuroraTextButton(onClick = { wantsOtherAccount = true }) {
                                Text(stringResource(R.string.splash_other_account))
                            }
                        }

                        showLoginButtons -> SignInChoices(
                            enabled = !isPickingAccount && isOnline,
                            isPickingAccount = isPickingAccount,
                            onGoogle = {
                                if (canMicroGLogin) {
                                    isPickingAccount = true
                                    accountLauncher.launch(
                                        AccountManager.newChooseAccountIntent(
                                            null,
                                            null,
                                            arrayOf(GOOGLE_ACCOUNT_TYPE),
                                            null,
                                            null,
                                            null,
                                            null
                                        )
                                    )
                                } else {
                                    onNavigateTo(Destination.GoogleLogin())
                                }
                            },
                            onAnonymous = {
                                if (TvSupport.isTv) {
                                    val key = Preferences.PREFERENCE_DISPENSER_URLS
                                    if (Preferences.getStringSet(context, key).isEmpty()) {
                                        Preferences.putStringSet(context, key, setOf(Constants.URL_DISPENSER))
                                    }
                                    anonymousRequested = true
                                }
                                viewModel.buildAnonymousAuthData()
                            },
                            hasDispenser = hasDispenser,
                            onGuest = if (!allowGuest) null else ({
                                if (!viewModel.authProvider.isSignedIn) {
                                    onNavigateTo(guestDestination(deepLinkPackageName, deepLinkDevId))
                                }
                            })
                        )
                    }

                    if (failure?.dispenserProblem == true && !isLoading) {
                        AuroraTextButton(onClick = { onNavigateTo(Destination.Dispenser) }) {
                            Text(stringResource(R.string.pref_dispenser_title))
                        }
                    }
                }
            }
        }
    }
}

internal fun guestDestination(packageName: String?, devId: String?): Destination = when {
    !devId.isNullOrBlank() -> Destination.DevProfile(devId)
    !packageName.isNullOrBlank() -> Destination.AppDetails(packageName)
    else -> Destination.Search
}

@Composable
internal fun SignInChoices(
    enabled: Boolean,
    isPickingAccount: Boolean,
    onGoogle: () -> Unit,
    onAnonymous: () -> Unit,
    hasDispenser: Boolean = true,
    onGuest: (() -> Unit)? = null
) {
    if (onGuest != null) {
        AuroraButton(
            modifier = Modifier.fillMaxWidth().firstFocusOnTv(),
            enabled = enabled, onClick = onGuest
        ) { Text(stringResource(R.string.soul_guest)) }
        AuroraOutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled, onClick = onGoogle
        ) { Text(stringResource(R.string.account_google)) }
    } else {
        AuroraButton(
            modifier = Modifier.fillMaxWidth().firstFocusOnTv(),
            enabled = enabled, onClick = onGoogle
        ) { Text(stringResource(R.string.account_google)) }
    }
    if (BuildConfig.SHOW_ANONYMOUS_LOGIN && hasDispenser) {
        AuroraOutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            onClick = onAnonymous
        ) {
            Text(stringResource(R.string.account_anonymous))
        }
    }
    if (isPickingAccount) {
        CircularProgressIndicator(
            modifier = Modifier.size(dimensionResource(R.dimen.icon_size_default)),
            strokeWidth = 2.dp
        )
    }
}

@Composable
private fun statusText(authState: AuthState): String = when (authState) {
    AuthState.Init -> stringResource(R.string.session_init)
    AuthState.Available -> stringResource(R.string.session_verifying)
    AuthState.Fetching -> stringResource(R.string.requesting_new_session)
    AuthState.Verifying -> stringResource(R.string.verifying_new_session)
    AuthState.Valid -> stringResource(R.string.session_verifying)
    AuthState.SignedIn -> stringResource(R.string.session_good)
    AuthState.Unavailable, AuthState.SignedOut -> stringResource(R.string.session_login)
    is AuthState.PendingAccountManager -> stringResource(R.string.requesting_new_session)
    is AuthState.Failed -> authState.status
}
