package org.parres.kotlin_example

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.io.File
import java.math.BigInteger
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.bouncycastle.crypto.ec.CustomNamedCurves
import org.bouncycastle.crypto.params.ECDomainParameters
import org.parres.kotlin_example.ui.theme.KotlinTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val dbPath = File(filesDir, "db.db")
        val mdk = uniffi.mdk_uniffi.newMdk(dbPath.absolutePath)
        Log.d(TAG, "MDK instance ready at ${dbPath.absolutePath}")

        setContent {
            KotlinTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    KeyPackageScreen(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(16.dp),
                        mdk = mdk
                    )
                }
            }
        }
    }
}

@Composable
fun KeyPackageScreen(
    modifier: Modifier = Modifier,
    mdk: uniffi.mdk_uniffi.MdkInterface? = null
) {
    var privateKeyHex by rememberSaveable { mutableStateOf("") }
    var publicKey by rememberSaveable { mutableStateOf("") }
    var relayInput by rememberSaveable { mutableStateOf("wss://relay.example.com") }
    var result by remember { mutableStateOf<uniffi.mdk_uniffi.KeyPackageResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var isGeneratingKeys by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Key Package Builder",
            style = MaterialTheme.typography.headlineSmall
        )

        Button(
            onClick = {
                scope.launch {
                    try {
                        isGeneratingKeys = true
                        error = null
                        val (priv, pub) = withContext(Dispatchers.Default) {
                            generateNostrKeyPair()
                        }
                        privateKeyHex = priv
                        publicKey = pub
                        result = null
                    } catch (e: Exception) {
                        error = e.message ?: "Failed to generate key pair"
                        Log.e(TAG, "Key generation failed", e)
                    } finally {
                        isGeneratingKeys = false
                    }
                }
            },
            enabled = !isGeneratingKeys,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isGeneratingKeys) {
                CircularProgressIndicator(
                    modifier = Modifier.height(24.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text("Generate Nostr Keys")
            }
        }

        if (privateKeyHex.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Private Key (keep secret)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    SelectionContainer {
                        Text(
                            text = privateKeyHex,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        if (publicKey.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Derived Public Key",
                        style = MaterialTheme.typography.titleSmall
                    )
                    SelectionContainer {
                        Text(
                            text = publicKey,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = relayInput,
            onValueChange = { relayInput = it },
            label = { Text("Relays (comma separated)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                if (mdk == null) {
                    error = "MDK not initialized"
                    return@Button
                }
                if (publicKey.isBlank()) {
                    error = "Generate a key pair first"
                    return@Button
                }

                val relays = relayInput.split(",")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }

                scope.launch {
                    try {
                        isLoading = true
                        error = null
                        result = null
                        val created = withContext(Dispatchers.IO) {
                            mdk.createKeyPackageForEvent(
                                publicKey = publicKey,
                                relays = relays
                            )
                        }
                        result = created
                    } catch (e: Exception) {
                        error = e.message ?: "Unknown error"
                        Log.e(TAG, "Failed to create key package", e)
                    } finally {
                        isLoading = false
                    }
                }
            },
            enabled = !isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.height(24.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text("Create Key Package")
            }
        }

        error?.let {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        result?.let { keyPackageResult ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .padding(12.dp)
                        .height(200.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Key Package",
                        style = MaterialTheme.typography.titleMedium
                    )
                    SelectionContainer {
                        Text(
                            text = keyPackageResult.keyPackage,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tags",
                        style = MaterialTheme.typography.titleMedium
                    )
                    SelectionContainer {
                        Text(
                            text = if (keyPackageResult.tags.isEmpty()) {
                                "[]"
                            } else {
                                keyPackageResult.tags.joinToString("\n") {
                                    it.joinToString(prefix = "[", postfix = "]", separator = ", ")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        text = "Publish this as a kind 443 event to your relays.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun KeyPackagePreview() {
    KotlinTheme {
        KeyPackageScreen()
    }
}

private const val TAG = "MainActivity"

private val CURVE_PARAMS = CustomNamedCurves.getByName("secp256k1")
private val DOMAIN_PARAMS = ECDomainParameters(
    CURVE_PARAMS.curve,
    CURVE_PARAMS.g,
    CURVE_PARAMS.n,
    CURVE_PARAMS.h
)
private val secureRandom = SecureRandom()

private fun generateNostrKeyPair(): Pair<String, String> {
    val privateBytes = generatePrivateKeyBytes()
    val privateHex = privateBytes.toHex()
    val publicHex = deriveSchnorrPublicKey(privateBytes)
    return privateHex to publicHex
}

private fun generatePrivateKeyBytes(): ByteArray {
    while (true) {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        val d = BigInteger(1, bytes)
        if (d != BigInteger.ZERO && d < CURVE_PARAMS.n) {
            return bytes
        }
    }
}

private fun deriveSchnorrPublicKey(privateKey: ByteArray): String {
    val d = BigInteger(1, privateKey)
    val point = DOMAIN_PARAMS.g.multiply(d).normalize()
    val xBytes = point.affineXCoord.encoded
    return xBytes.toHex()
}

private fun ByteArray.toHex(): String =
    joinToString("") { byte -> "%02x".format(byte.toInt() and 0xFF) }