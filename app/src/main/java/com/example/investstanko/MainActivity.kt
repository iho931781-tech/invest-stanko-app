package com.example.investstanko

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val PHONE = "+74951059370"
const val EMAIL = "investstanok@yandex.ru"
const val SITE = "https://investstanko.ru/"

data class News(val date: String, val title: String)

val news = listOf(
    News("01.10.2026", "Модернизация тяжелого горизонтально-расточного станка SKODA W160"),
    News("27.04.2026", "Приглашаем на выставку Металлообработка-2026, павильон 1, зал 03, стенд ЗВ110"),
    News("26.04.2025", "Изготовлен координатно-расточной станок 2Е470АФ1")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { App() } }
    }
}

fun openUrl(ctx: android.content.Context, url: String) =
    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App() {
    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val tabs = listOf(
        Triple("home", "Главная", Icons.Default.Home),
        Triple("catalog", "Каталог", Icons.Default.List),
        Triple("request", "Заявка", Icons.Default.Edit),
        Triple("contacts", "Контакты", Icons.Default.Phone)
    )
    Scaffold(
        topBar = { TopAppBar(title = { Text("Инвест-Станко") }) },
        bottomBar = {
            NavigationBar {
                tabs.forEach { (r, label, icon) ->
                    NavigationBarItem(
                        selected = route == r,
                        onClick = { nav.navigate(r) { launchSingleTop = true; popUpTo("home") } },
                        icon = { Icon(icon, label) },
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { pad ->
        NavHost(nav, "home", Modifier.padding(pad)) {
            composable("home") { Home() }
            composable("catalog") {
                Categories(
                    onCat = { id, name -> nav.navigate("products/$id/${Uri.encode(name)}") },
                    onSearch = { q -> nav.navigate("products/0/${Uri.encode(q)}") }
                )
            }
            composable(
                "products/{id}/{title}",
                arguments = listOf(
                    navArgument("id") { type = NavType.IntType },
                    navArgument("title") { type = NavType.StringType }
                )
            ) { e ->
                Products(
                    e.arguments?.getInt("id") ?: 0,
                    e.arguments?.getString("title").orEmpty()
                )
            }
            composable("request") { Request() }
            composable("contacts") { Contacts() }
        }
    }
}

@Composable
fun Home() = LazyColumn(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    item {
        Text("Токарные патроны и станочная оснастка", style = MaterialTheme.typography.headlineSmall)
        Text("30 лет поставок станков и оснастки в РФ. Доставка по России, гарантия 12 месяцев.")
    }
    item { Text("Новости", style = MaterialTheme.typography.titleMedium) }
    items(news) { n ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(n.date, style = MaterialTheme.typography.labelMedium)
                Text(n.title)
            }
        }
    }
}

@Composable
fun Categories(onCat: (Int, String) -> Unit, onSearch: (String) -> Unit) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var cats by remember { mutableStateOf<List<Cat>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reload) {
        err = null
        try { cats = withContext(Dispatchers.IO) { Api.categories() } }
        catch (e: Exception) { err = e.message ?: "ошибка сети" }
    }

    Column(Modifier.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(q, { q = it }, label = { Text("Поиск товара") },
                modifier = Modifier.weight(1f), singleLine = true)
            Spacer(Modifier.width(8.dp))
            Button(onClick = { onSearch(q.trim()) }, enabled = q.isNotBlank()) { Text("Найти") }
        }
        Spacer(Modifier.height(8.dp))
        when {
            err != null -> Column {
                Text("Не удалось загрузить каталог: $err")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ reload++ }) { Text("Повторить") }
                    OutlinedButton({ openUrl(ctx, SITE) }) { Text("Открыть сайт") }
                }
            }
            cats == null -> CircularProgressIndicator()
            else -> LazyColumn {
                items(cats!!) { c ->
                    ListItem(
                        headlineContent = { Text(c.name) },
                        trailingContent = { Text("${c.count}") },
                        modifier = Modifier.clickable { onCat(c.id, c.name) }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
fun Products(categoryId: Int, title: String) {
    val ctx = LocalContext.current
    val list = remember { mutableStateListOf<Product>() }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(page) {
        loading = true; err = null
        try {
            val r = withContext(Dispatchers.IO) { Api.products(categoryId, title, page) }
            list.addAll(r)
            if (r.size < 20) done = true
        } catch (e: Exception) {
            err = e.message ?: "ошибка сети"
            if (page > 1) done = true
        }
        loading = false
    }

    LazyColumn(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(title, style = MaterialTheme.typography.titleLarge) }
        items(list) { p ->
            Card(Modifier.fillMaxWidth().clickable { if (p.link.isNotBlank()) openUrl(ctx, p.link) }) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = p.image, contentDescription = p.name,
                        modifier = Modifier.size(72.dp), contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(p.name, style = MaterialTheme.typography.bodyLarge)
                        Text(p.price ?: "Цена по запросу", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        item {
            when {
                loading -> CircularProgressIndicator()
                err != null && list.isEmpty() -> Text("Ошибка: $err")
                list.isEmpty() -> Text("Ничего не найдено")
                !done -> Button({ page++ }, Modifier.fillMaxWidth()) { Text("Показать ещё") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
fun Request() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    Column(
        Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Не нашли нужное? Оставьте заявку, мы подберём модель и пришлём коммерческое предложение.")
        OutlinedTextField(name, { name = it }, label = { Text("Имя") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(phone, { phone = it }, label = { Text("Телефон") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(text, { text = it }, label = { Text("Что нужно") }, modifier = Modifier.fillMaxWidth(), minLines = 4)
        Button(
            enabled = name.isNotBlank() && phone.isNotBlank(),
            onClick = {
                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL")).apply {
                    putExtra(Intent.EXTRA_SUBJECT, "Заявка из приложения")
                    putExtra(Intent.EXTRA_TEXT, "Имя: $name\nТелефон: $phone\n\n$text")
                }
                ctx.startActivity(i)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Отправить заявку") }
    }
}

@Composable
fun Contacts() {
    val ctx = LocalContext.current
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("ООО «Инвест-Станко»", style = MaterialTheme.typography.titleLarge)
        Text("141400, Московская обл., г. Химки, ул. Спартаковская, 5/7, офис 4")
        Text("Пн–Пт: 8:00–17:00")
        Button({ ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$PHONE"))) },
            Modifier.fillMaxWidth()) { Text("Позвонить +7 (495) 105-93-70") }
        OutlinedButton({ ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$EMAIL"))) },
            Modifier.fillMaxWidth()) { Text("Написать на почту") }
        OutlinedButton({ openUrl(ctx, "geo:0,0?q=" + Uri.encode("Химки, Спартаковская 5/7")) },
            Modifier.fillMaxWidth()) { Text("Показать на карте") }
        OutlinedButton({ openUrl(ctx, SITE) }, Modifier.fillMaxWidth()) { Text("Открыть сайт") }
    }
}
