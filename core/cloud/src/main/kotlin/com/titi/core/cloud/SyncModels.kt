package com.titi.core.cloud

import kotlinx.serialization.Serializable

/** Identité de la télé auprès du site : identifiant public et clé secrète (à garder chiffrée sur la télé). */
@Serializable
data class Device(val id: String, val key: String)

/** Code à afficher sur la télé, valable jusqu'à `expiresAt` (millisecondes depuis 1970). */
@Serializable
data class TvCode(val code: String, val expiresAt: Long)

/** État d'un code : déjà utilisé sur le site, expiré, et version actuelle des listes de la télé. */
@Serializable
data class CodeStatus(val used: Boolean, val expired: Boolean, val listsVersion: Int)

enum class ListKind { M3U, XTREAM, STALKER }

/** Une liste saisie sur le site, avec ses secrets (reçus seulement par la télé). */
@Serializable
data class RemoteList(
    val id: String,
    val kind: ListKind,
    val name: String,
    val position: Int,
    val url: String,
    val username: String,
    val password: String,
    val mac: String,
    val epgUrl: String,
)

/** Les listes de la télé et leur numéro de version (il augmente à chaque changement sur le site). */
@Serializable
data class RemoteLists(val version: Int, val lists: List<RemoteList>)

/** Erreurs possibles en parlant au site. */
sealed class SyncException(message: String) : Exception(message) {
    /** Pas de réseau, ou site injoignable. */
    class Offline : SyncException("site injoignable")

    /** La clé de la télé est refusée (télé inconnue du site). */
    class Unauthorized : SyncException("clé refusée")

    /** Le site a répondu par une erreur. */
    class Server(code: Int) : SyncException("erreur du site ($code)")
}
