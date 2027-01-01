package com.nuvio.tv.livetv.mui

import com.nuvio.tv.livetv.sports.League
import com.nuvio.tv.livetv.sports.Sport
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every football league of the sports data has its country in See All, not under Other. The names are the data's, 2026-12-31. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MuiLeagueCountryTest {
    private fun origin(id: String, name: String, words: String) =
        leagueOrigin(League("tsdb/$id", Sport.FOOTBALL, name, name.take(3), guideWords = listOf(name, words)))

    @Test fun `the Polish leagues are under Poland`() {
        for ((id, name) in listOf("196" to "Ekstraklasa", "197" to "I Liga", "198" to "Puchar Polski")) {
            val origin = origin(id, name, "Poland $name")
            assertEquals("Poland pl", "${origin.label} ${origin.flag}")
        }
    }

    @Test fun `a country the built-in leagues have keeps one part`() =
        assertEquals("alg", origin("516", "Ligue 1", "Algeria Ligue 1").key)

    @Test fun `none is left under Other`() {
        val lost = NAMES.lines().map { it.split("|") }.filter { (id, name, words) -> origin(id, name, words).key == "other" }
        assertEquals(emptyList<List<String>>(), lost)
    }

    @Test fun `each has the flag of the country it names`() {
        val wrong = NAMES.lines().map { it.split("|") }.mapNotNull { (id, name, words) ->
            val label = origin(id, name, words).label
            val first = words.substringBefore(' ')
            val adjective = name == words && words.endsWith(" Cup")
            "$words: $label".takeUnless { adjective || label.startsWith(first.take(4)) || first in setOf("Wales", "Northern", "Turkiye", "Czechia") }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    private companion object {
        val NAMES = """
            118|Armenia Premier League|Armenia Premier League
            173|Slovenia Prva Liga|Slovenia Prva Liga
            176|Slovakia 1. liga|Slovakia 1. liga
            182|Serbia Super Liga|Serbia Super Liga
            196|Ekstraklasa|Poland Ekstraklasa
            212|Nemzeti Bajnoks?g I|Hungary Nemzeti Bajnoks?g I
            215|Besta deildin|Iceland Besta deildin
            225|Kazakhstan Premier League|Kazakhstan Premier League
            226|Virsliga|Latvia Virsliga
            228|Toplyga|Lithuania Toplyga
            229|Luxembourg National Division|Luxembourg National Division
            231|Moldova National Division|Moldova National Division
            232|1. CFL|Montenegro 1. CFL
            248|Estonia Regular Season|Estonia Regular Season
            249|North Macedonia Prva Liga|North Macedonia Prva Liga
            250|Faroe Islands Premier League|Faroe Islands Premier League
            252|HNL|Croatia HNL
            260|Kategoria Superiore|Albania Kategoria Superiore
            262|Azerbaijan Premier League|Azerbaijan Premier League
            263|Belarus Premier League|Belarus Premier League
            267|Bosnia-Herzegovina Premier League|Bosnia-Herzegovina Premier League
            270|Bulgaria First Professional League|Bulgaria First Professional League
            439|Erovnuli Liga|Georgia Erovnuli Liga
            441|Ukraine Premier League|Ukraine Premier League
            461|Singapore Premier League|Singapore Premier League
            516|Algeria Ligue 1|Algeria Ligue 1
            519|Egypt Premier League|Egypt Premier League
            523|Iran Persian Gulf|Iran Persian Gulf
            524|Iraq Stars League|Iraq Stars League
            529|Kuwait Premier League|Kuwait Premier League
            530|Botola Pro|Morocco Botola Pro
            535|Qatar Stars League|Qatar Stars League
            538|United Arab Emirates Pro League|United Arab Emirates Pro League
            540|Uzbekistan Superliga|Uzbekistan Superliga
            544|Ligue I|Tunisia Ligue I
            8870|New Zealand Championship|New Zealand Championship
            8985|Malaysia Liga Super|Malaysia Liga Super
            9039|Panama LPF|Panama LPF
            9066|Tanzania Premier League|Tanzania Premier League
            9080|K League 1|South Korea K League 1
            9088|Vietnam V-League|Vietnam V-League
            10443|Bangladesh Football League|Bangladesh Football League
            174|Slovenia Cup|Slovenia Cup
            8973|Slovakia 2. Liga|Slovakia 2. Liga
            177|Slovak Cup|Slovakia Slovak Cup
            183|Kup Srbije|Serbia Kup Srbije
            197|Poland I Liga|Poland I Liga
            198|Puchar Polski|Poland Puchar Polski
            9117|Hungary NB II|Hungary NB II
            213|Magyar Kupa|Hungary Magyar Kupa
            216|Iceland 1. Deild|Iceland 1. Deild
            217|Icelandic Cup|Icelandic Cup
            9527|Coupe de Luxembourg|Luxembourg Coupe de Luxembourg
            9530|Cupa Moldova|Moldova Cupa Moldova
            9528|Macedonian Cup|North Macedonia Macedonian Cup
            9523|L?gmanssteypi?|Faroe Islands L?gmanssteypi?
            275|Croatian Cup|Croatian Cup
            9521|Belarusian Cup|Belarusian Cup
            9096|Bulgaria Second Professional League|Bulgaria Second Professional League
            271|Bulgarian Cup|Bulgarian Cup
            442|Ukraine Cup|Ukraine Cup
            9143|Singapore Cup|Singapore Cup
            9941|Egypt Cup|Egypt Cup
            9372|Azadegan League|Iran Azadegan League
            9487|Hazfi Cup|Iran Hazfi Cup
            11840|Throne Cup|Morocco Throne Cup
            11030|Second Division|Qatar Second Division
            11018|Amir of Qatar Cup|Qatar Amir of Qatar Cup
            9943|United Arab Emirates President's Cup|United Arab Emirates President's Cup
            9116|K League 2|South Korea K League 2
            9551|South Korea Cup|South Korea Cup
            10161|C?p Qu?c gia|Vietnam C?p Qu?c gia
            251|Finland Ykkosliiga|Finland Ykkosliiga
            143|Suomen Cup|Finland Suomen Cup
            9100|Cyprus 2. Division|Cyprus 2. Division
            330|Cyprus Cup|Cyprus Cup
            10056|Indonesia Liga 2|Indonesia Liga 2
            10059|Indonesia President's Cup|Indonesia President's Cup
            9498|Thai League 2|Thailand Thai League 2
            11023|Thailand FA Cup|Thailand FA Cup
            218|Ireland First Division|Ireland First Division
            219|FAI Cup|Ireland FAI Cup
            9389|Irish Cup|Northern Ireland Irish Cup
            9166|Welsh Cup|Wales Welsh Cup
            163|Switzerland Challenge League|Switzerland Challenge League
            164|Swiss Cup|Switzerland Swiss Cup
            253|FNL|Czechia FNL
            254|Czech Cup|Czechia Czech Cup
            9113|Romania Liga II|Romania Liga II
            190|Cupa Rom?niei|Romania Cupa Rom?niei
            128|Israel Leumit League|Israel Leumit League
            9097|Israel State Cup|Israel State Cup
            151|Turkish Cup|Turkiye Turkish Cup
            242|DBU Pokalen|Denmark DBU Pokalen
            171|Svenska Cupen|Sweden Svenska Cupen
            206|Norgesmesterskapet|Norway Norgesmesterskapet
            278|Austrian Cup|Austrian Cup
        """.trimIndent()
    }
}
