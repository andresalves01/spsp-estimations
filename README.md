# Escalonamento de projetos de software com durações reais

Código e artigo do trabalho final de Otimização de Sistemas (PUC Minas, 2026/2, Prof. Maury Gouvêa).

O trabalho resolve o escalonamento de projetos de software (SPSP) com o NSGA-II, minimizando duração e custo, no modelo de Alba & Chicano (2007). A diferença é que cada tarefa recebe uma issue real de um projeto da Apache: o plano é feito com uma estimativa da duração e depois julgado com a duração que a issue teve de fato. O artigo está em `article/`.

## Como rodar

Precisa de um JDK 17 ou mais novo. O wrapper do Gradle baixa o resto, inclusive o Java 21 se ele não estiver instalado.

```bash
./gradlew build          # compila e roda os testes
./gradlew installDist    # gera build/install/spsp/bin/spsp
```

Os comandos rodam a partir da raiz do repositório, e `spsp help` mostra as opções. Para refazer o estudo inteiro:

```bash
spsp=build/install/spsp/bin/spsp
$spsp run-grid --jobs 12
$spsp run-grid --approaches oracle --jobs 12
$spsp summarise-study
$spsp analyse
$spsp article-assets
(cd article && latexmk -pdf main.tex)
```

O estudo levou cerca de 3 horas num i7-9750H com 12 threads, quase tudo nos dois `run-grid`. Os resultados vão para `results/`, que fica fora do git. As tabelas e figuras do artigo já estão em `article/generated/`, então dá para compilar o artigo sem rodar nada.

Para rodar uma execução só: `$spsp run-one --benchmark inst20-10-10-5 --run 0 --approach regression`.

`spsp sanity-check` compara o NSGA-II daqui com as fronteiras publicadas por Chicano et al. (2011), usando os esforços e salários sintéticos originais das instâncias.

## Organização

- `src/main/java/spsp/`: o código. As partes principais são `evaluation` (o modelo), `planning` (os estimadores e o oráculo), `optimisation` (o NSGA-II) e `study`/`analysis` (o julgamento, a estatística e as tabelas do artigo).
- `src/test/`: testes JUnit.
- `data/instances/`: as 18 instâncias de Alba & Chicano usadas no estudo, de <https://tracer.lcc.uma.es/problems/psp/instances/>. As de `chicano-2011-figures/` só servem para o `sanity-check`.
- `data/tcc-errors/`: estimativas e durações das issues (base SmartSHARK 2.2), tiradas do meu TCC.
- `article/`: o artigo, no template da SBC.

As referências estão no artigo.
