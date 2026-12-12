СБОРКА JAR

Вариант А: через GitHub (ничего ставить не нужно)
1. Создай репозиторий на github.com и загрузи в него ВСЁ содержимое этой папки
   (включая скрытую папку .github).
2. Вкладка Actions -> build -> Run workflow.
3. Через 2-4 минуты открой завершённый запуск -> Artifacts -> simple-xray-jar.
   Внутри будет simple-xray-1.0.0.jar (файл -sources.jar не нужен).

Вариант Б: локально (нужна Java 21 и Gradle 9.x)
   gradle build        -> jar в build/libs/

Если в gradle.properties версии не подошли (ошибка "could not resolve ..."),
открой https://fabricmc.net/develop , выбери 1.21.11 и перепиши
yarn_mappings, loader_version, fabric_version оттуда.
Если ругается на версию Gradle - поменяй gradle-version в .github/workflows/build.yml.

УСТАНОВКА
Fabric Loader 1.21.11 + Fabric API + simple-xray.jar в папку mods.
X - вкл/выкл, Z - меню. Не совместим с Sodium/Embeddium.
