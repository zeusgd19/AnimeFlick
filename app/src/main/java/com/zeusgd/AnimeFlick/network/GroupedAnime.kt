import com.zeusgd.AnimeFlick.model.AiringAnime
import com.zeusgd.AnimeFlick.network.RetrofitInstance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Animes en emisión agrupados por día de la semana ("Lunes"…"Domingo"), tal y como
 * los devuelve /api/airing-animes de la web. Usa el mismo cliente (y dominio) que el resto.
 */
suspend fun getAiringAnimesGroupedByWeekday(): Map<String, List<AiringAnime>> = withContext(Dispatchers.IO) {
    try {
        RetrofitInstance.api.getGroupedAiringAnimes()
            .mapValues { (_, list) ->
                list.filter { (it.slug as String?) != null && (it.title as String?) != null }
            }
    } catch (e: Exception) {
        e.printStackTrace()
        emptyMap()
    }
}
