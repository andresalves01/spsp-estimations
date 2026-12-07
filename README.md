# Escalonamento de projetos de software com durações reais

Código e artigo do trabalho final de Otimização de Sistemas (PUC Minas, 2026/2, Prof. Maury Gouvêa).

O problema é o escalonamento de projetos de software (SPSP) com dois objetivos: decidir quanto cada empregado dedica
a cada tarefa, respeitando a precedência entre tarefas, as habilidades exigidas e a carga de cada empregado, de modo a
minimizar a duração e o custo do projeto. O modelo é o de Alba & Chicano (2007) e Chicano et al. (2011), resolvido
com o NSGA-II do jMetal nas instâncias públicas de Málaga. A sobrecarga de um empregado é reparada normalizando as
suas dedicações (Minku et al. 2014).

Cada tarefa corresponde a uma *issue* real de um projeto Apache (base SmartSHARK 2.2), com a estimativa feita antes do
trabalho e a duração observada. O estudo planeja com três estimadores (constante, analogia e regressão), cada um
multiplicado por um fator de calibração aprendido nos erros das *issues* de treino, e julga cada plano executando-o
de novo com as durações observadas. Um oráculo, que planeja já conhecendo essas durações, mede quanto se perde por não
conhecê-las.

## Estrutura do repositório

| Caminho | Conteúdo |
|---|---|
| `data/instances/` | As 18 instâncias do grupo 2 de Málaga; `chicano-2011-figures/` guarda as quatro do grupo 1 usadas só na comparação com Chicano et al. (2011). Origem e checksums no `README.md` da pasta |
| `data/tcc-errors/` | Estimativas e durações observadas das *issues* de treino (697) e de teste (996), tipos, analogias e a experiência dos executores. Origem e checksums no `README.md` da pasta |
| `src/main/java/spsp/` | A implementação (Java 21, jMetal 6): `data`, `instance`, `planning` (os estimadores e o oráculo), `evaluation` (o modelo), `optimisation` (NSGA-II), `study` (registros, julgamento e resumos), `analysis` (tabelas, estatística, figuras e as tabelas do artigo), `sanity` (comparação com Chicano et al.) e `cli` |
| `src/test/` | Testes JUnit: valores calculados à mão a partir das equações de Chicano et al. (2011) e Minku et al. (2014), e valores de referência de uma implementação anterior em Python (`resources/reference/`) |
| `article/` | O artigo (template SBC); `generated/` guarda as tabelas e as duas figuras, escritas por `spsp article-assets` |
| `results/` | Tudo o que os comandos escrevem: registros, tabelas e figuras do estudo e a comparação com Chicano et al. (fora do git) |

## Como compilar e rodar

Basta um JDK 17 ou mais novo, para rodar o Gradle 9. O wrapper do Gradle baixa o Gradle, as dependências e, se não
houver um JDK 21 instalado, o toolchain Java 21.

```bash
./gradlew build          # compila e roda os testes
./gradlew installDist    # o executável, build/install/spsp/bin/spsp
```

Rode o executável a partir da raiz do repositório, que contém `data/`. `spsp help` lista os seis comandos e as suas
opções: `run-one`, `run-grid`, `summarise-study`, `analyse`, `sanity-check` e `article-assets`.

O estudo completo, dos registros ao artigo (cerca de 3 h 10 min em 12 threads):

```bash
spsp=build/install/spsp/bin/spsp
$spsp run-grid --jobs 12                          # 18 instâncias x execuções 0-29 x cada abordagem, menos o oráculo
$spsp run-grid --approaches oracle --jobs 12      # o oráculo, só quando nomeado
$spsp summarise-study                             # um resumo por execução, a partir dos registros
$spsp analyse                                     # tabelas e figuras do estudo, em results/study-analysis/
$spsp article-assets                              # as tabelas e as figuras do artigo, a partir desses CSVs
(cd article && latexmk -pdf main.tex)
```

Os registros vão para `results/` (`--results DIR` nos quatro primeiros comandos). `run-grid` grava um registro por
(instância, execução, abordagem) em `<results>/<instância>/run-<NN>/<abordagem>.json`, pula os registros já
gravados e transforma uma exceção num registro `failed` sem parar. `--benchmarks`, `--runs` (`0-3 7`),
`--approaches` e `--evals` (padrão 100.000, como em Chicano et al. 2011) restringem a grade. Uma pasta não mistura
registros com outro número de avaliações ou de outro esquema. `run-one --benchmark inst20-10-10-5 --run 0 --approach
regression` roda um único registro. As abordagens são `constant`, `analogy`, `regression`, `probabilistic` (um extra
que otimiza o P90 sobre cenários) e `oracle`.

## Comparação com Chicano et al. (2011)

`spsp sanity-check --jobs 11` roda o NSGA-II do estudo nas cinco instâncias das Figs. 2–6 de Chicano et al. (2011) e
em três outras do grupo 2, com os esforços e salários sintéticos de Málaga (durações em meses), 31 execuções de
100.000 avaliações por instância, e grava em `results/sanity/` a superfície de 50% de atingimento e a melhor
fronteira de cada instância (`cd results/sanity && pdflatex sanity-check.tex` desenha uma página por instância).
Todas as execuções terminam com planos viáveis, e toda fronteira tem a forma das figuras do artigo, convexa e
decrescente, na mesma escala de custo. As duas pontas diferem por duas decisões do modelo. Na ponta barata, as
dedicações em oito níveis obrigam todo empregado alocado a dedicar ao menos 1/7, o que encarece os planos mais
baratos: na instância da Fig. 6, a superfície começa em 773 mil, contra 727 mil do NSGA-II do artigo. Na ponta
curta, a sobrecarga reparada em vez de proibida deixa todos trabalharem em tempo integral até o fim, e a menor
duração cai no limite de capacidade, a soma dos esforços dividida pelo número de empregados: 18 meses na mesma
instância, contra 28 no artigo.

## Dados

- **Instâncias:** geradas por Alba & Chicano, de <https://tracer.lcc.uma.es/problems/psp/instances/>.
- **Issues:** SmartSHARK 2.2. As estimativas e as durações vêm do trabalho de conclusão de curso do autor, com divisão
  temporal entre treino e teste.
- **Experiência e salários:** cada empregado recebe uma experiência sorteada (com a semente da execução) entre as
  linhas de código acumuladas pelos executores das *issues* do estudo. O salário cresce com o logaritmo dela, do menor
  ao maior salário da instância de Málaga (Mincer 1974).

## Referências

- Alba, E.; Chicano, F. Software project management with GAs. *Information Sciences*, 177(11), 2007.
- Chicano, F.; Luna, F.; Nebro, A. J.; Alba, E. Using multi-objective metaheuristics to solve the software project
  scheduling problem. *GECCO*, 2011. doi:10.1145/2001576.2001833
- Minku, L. L.; Sudholt, D.; Yao, X. Improved evolutionary algorithm design for the project scheduling problem based
  on runtime analysis. *IEEE TSE*, 40(1), 2014.
- Deb, K. et al. A fast and elitist multiobjective genetic algorithm: NSGA-II. *IEEE TEC*, 6(2), 2002.
- Durillo, J. J.; Nebro, A. J. jMetal: a Java framework for multi-objective optimization. *Advances in Engineering
  Software*, 42(10), 2011.
- Ishibuchi, H.; Imada, R.; Setoguchi, Y.; Nojima, Y. How to specify a reference point in hypervolume calculation for
  fair performance comparison. *Evolutionary Computation*, 26(3), 2018.
- Mincer, J. *Schooling, Experience, and Earnings*. NBER, 1974.
