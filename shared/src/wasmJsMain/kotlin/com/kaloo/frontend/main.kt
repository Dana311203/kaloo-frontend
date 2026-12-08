package com.kaloo.frontend

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import kotlinx.browser.document
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun startWebAuthnJs(action: String, username: String, role: String): Unit = js(
    """
    (async function() {
        window.__kalooBioStatus = "PENDING";
        try {
            if (!window.PublicKeyCredential) {
                window.__kalooBioStatus = "ERR:Este navegador no soporta inicio con huella.";
                return;
            }
            if (action === "REGISTER") {
                var challenge = new Uint8Array(32);
                window.crypto.getRandomValues(challenge);
                var userId = new Uint8Array(16);
                window.crypto.getRandomValues(userId);
                var cred = await navigator.credentials.create({
                    publicKey: {
                        challenge: challenge,
                        rp: { name: "Kaloo Fitness" },
                        user: {
                            id: userId,
                            name: username,
                            displayName: username
                        },
                        pubKeyCredParams: [
                            { type: "public-key", alg: -7 },
                            { type: "public-key", alg: -257 }
                        ],
                        authenticatorSelection: {
                            authenticatorAttachment: "platform",
                            userVerification: "required"
                        },
                        timeout: 60000
                    }
                });
                var rawBytes = new Uint8Array(cred.rawId);
                var bin = "";
                for (var i = 0; i < rawBytes.length; i++) {
                    bin += String.fromCharCode(rawBytes[i]);
                }
                localStorage.setItem("kaloo_bio_cred_id", btoa(bin));
                localStorage.setItem("kaloo_bio_user", username);
                localStorage.setItem("kaloo_bio_role", role);
                window.__kalooBioStatus = "OK:" + username + ":" + role;
            } else {
                var savedCred = localStorage.getItem("kaloo_bio_cred_id");
                var savedUser = localStorage.getItem("kaloo_bio_user");
                var savedRole = localStorage.getItem("kaloo_bio_role") || "CLIENTE";
                if (!savedCred || !savedUser) {
                    window.__kalooBioStatus = "ERR:Primero inicia sesión con usuario y contraseña marcando 'Vincular huella'.";
                    return;
                }
                var rawBin = atob(savedCred);
                var credBytes = new Uint8Array(rawBin.length);
                for (var j = 0; j < rawBin.length; j++) {
                    credBytes[j] = rawBin.charCodeAt(j);
                }
                var getChallenge = new Uint8Array(32);
                window.crypto.getRandomValues(getChallenge);
                await navigator.credentials.get({
                    publicKey: {
                        challenge: getChallenge,
                        allowCredentials: [{
                            id: credBytes,
                            type: "public-key",
                            transports: ["internal"]
                        }],
                        userVerification: "required",
                        timeout: 60000
                    }
                });
                window.__kalooBioStatus = "OK:" + savedUser + ":" + savedRole;
            }
        } catch (e) {
            window.__kalooBioStatus = "ERR:Verificación biométrica cancelada o no disponible.";
        }
    })();
    """
)

private fun readWebAuthnStatusJs(): String = js("window.__kalooBioStatus || ''")

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    ComposeViewport(document.body!!) {
        val scope = rememberCoroutineScope()

        App(
            onBiometricAction = { action, username, role, onSuccess, onError ->
                scope.launch {
                    startWebAuthnJs(action, username, role)
                    var status = readWebAuthnStatusJs()
                    while (status == "PENDING" || status.isEmpty()) {
                        delay(150)
                        status = readWebAuthnStatusJs()
                    }
                    if (status.startsWith("OK:")) {
                        val parts = status.split(":")
                        val u = parts.getOrNull(1) ?: username
                        val r = parts.getOrNull(2) ?: role
                        onSuccess(u, r)
                    } else {
                        onError(status.removePrefix("ERR:"))
                    }
                }
            }
        )
    }
}