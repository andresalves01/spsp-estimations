# Dados do TCC

Estimativas e durações observadas das issues usadas no estudo, tiradas do meu TCC (base SmartSHARK 2.2). Durações em dias úteis.

- `similarity-inner-predictions.tsv`: as 697 issues de treino, de onde saem os fatores de calibração.
- `similarity-test-predictions.tsv`: as 996 issues de teste, de 76 projetos, que são ligadas às tarefas das instâncias.
- `analogy.tsv`: a estimativa por analogia, a mediana da duração das 5 issues anteriores mais parecidas pela descrição. Quando não existe issue anterior, o código usa a mediana do treino (5 dias), como no TCC.
- `experience.tsv`: as linhas de código que o executor de cada issue tinha escrito até o início dela. A experiência dos empregados é sorteada daqui.
- `issue-types.tsv`: o tipo de cada issue no Jira.

Dos arquivos de predições, o código lê `observed_business_days` (a duração observada) e `own_with_similarity_before_pressure` (a estimativa da regressão). As outras colunas são outros modelos do TCC e não são usadas.
