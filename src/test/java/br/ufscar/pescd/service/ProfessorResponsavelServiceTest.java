package br.ufscar.pescd.service;

import br.ufscar.pescd.dto.AnalyzeDocumentationFormDTO;
import br.ufscar.pescd.dto.ConcludeReportFormDTO;
import br.ufscar.pescd.dto.DocumentationDetailsResponse;
import br.ufscar.pescd.dto.OfferDetailsResponse;
import br.ufscar.pescd.dto.OfferStudentDetailsResponse;
import br.ufscar.pescd.dto.OfferStudentSummaryResponse;
import br.ufscar.pescd.dto.OfferSummaryResponse;
import br.ufscar.pescd.dto.ReportDetailsResponse;
import br.ufscar.pescd.dto.ResponsavelDashboardDTO;
import br.ufscar.pescd.dto.ResponsibleCloseOfferSummaryResponse;
import br.ufscar.pescd.entity.Documentation;
import br.ufscar.pescd.entity.Offer;
import br.ufscar.pescd.entity.OfferStudent;
import br.ufscar.pescd.entity.Report;
import br.ufscar.pescd.entity.StatusChangeLog;
import br.ufscar.pescd.entity.User;
import br.ufscar.pescd.entity.WorkPlan;
import br.ufscar.pescd.enums.OfferStatus;
import br.ufscar.pescd.enums.StudentOfferStatus;
import br.ufscar.pescd.repository.DocumentationRepository;
import br.ufscar.pescd.repository.OfferRepository;
import br.ufscar.pescd.repository.OfferStudentRepository;
import br.ufscar.pescd.repository.ReportRepository;
import br.ufscar.pescd.repository.StatusChangeLogRepository;
import br.ufscar.pescd.repository.WorkPlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfessorResponsavelServiceTest {

    private static final Long OFFER_ID = 1L;
    private static final Long STUDENT_ID = 2L;

    @Mock
    private OfferRepository offerRepository;

    @Mock
    private OfferStudentRepository offerStudentRepository;

    @Mock
    private WorkPlanRepository workPlanRepository;

    @Mock
    private ReportRepository reportRepository;

    @Mock
    private DocumentationRepository documentationRepository;

    @Mock
    private StatusChangeLogRepository statusChangeLogRepository;

    @Mock
    private OfferApiMapper offerApiMapper;

    @InjectMocks
    private ProfessorResponsavelService service;

    private User professor;
    private Offer offer;
    private OfferStudent enrollment;

    @BeforeEach
    void setUp() {
        professor = user(10L, "responsavel");

        offer = offer(OFFER_ID, "2025/1");
        offer.setResponsibleProfessor(professor);

        enrollment = new OfferStudent();
        enrollment.setId(100L);
        enrollment.setOffer(offer);
        enrollment.setStudent(user(STUDENT_ID, "aluno"));
    }

    @Test
    void dashboardAgrupaAlunosPorOfertaEOrdenaDoSemestreMaisRecente() {
        Offer antiga = offer(1L, "2024/2");
        Offer recente = offer(2L, "2025/1");
        antiga.setResponsibleProfessor(professor);
        recente.setResponsibleProfessor(professor);

        OfferStudent aluno1 = enrollmentIn(antiga);
        OfferStudent aluno2 = enrollmentIn(recente);
        OfferStudent aluno3 = enrollmentIn(recente);

        when(offerStudentRepository.findByOffer_ResponsibleProfessor(professor))
                .thenReturn(List.of(aluno1, aluno2, aluno3));

        List<ResponsavelDashboardDTO> dashboard = service.getDashboard(professor);

        assertThat(dashboard)
                .extracting(ResponsavelDashboardDTO::getOffer)
                .containsExactly(recente, antiga);
        assertThat(dashboard.get(0).getStudents())
                .containsExactlyInAnyOrder(aluno2, aluno3);
        assertThat(dashboard.get(1).getStudents()).containsExactly(aluno1);
    }

    @Test
    void dashboardSemAlunosRetornaListaVazia() {
        when(offerStudentRepository.findByOffer_ResponsibleProfessor(professor))
                .thenReturn(List.of());

        assertThat(service.getDashboard(professor)).isEmpty();
    }

    @Test
    void dashboardDaApiConverteCadaOfertaComSeusAlunos() {
        when(offerStudentRepository.findByOffer_ResponsibleProfessor(professor))
                .thenReturn(List.of(enrollment));
        OfferDetailsResponse response = mock(OfferDetailsResponse.class);
        when(offerApiMapper.toOfferDetails(offer, List.of(enrollment))).thenReturn(response);

        assertThat(service.getDashboardForApi(professor)).containsExactly(response);
        verify(offerApiMapper).toOfferDetails(offer, List.of(enrollment));
    }

    @Test
    void detalhesDaOfertaNaApiValidamResponsavelEUsamMapper() {
        givenOfferExists();
        when(offerStudentRepository.findByOffer(offer)).thenReturn(List.of(enrollment));
        OfferDetailsResponse response = mock(OfferDetailsResponse.class);
        when(offerApiMapper.toOfferDetails(offer, List.of(enrollment))).thenReturn(response);

        assertThat(service.getOfferDetailsForApi(OFFER_ID, professor)).isSameAs(response);
    }

    @Test
    void detalhesDaOfertaNegamAcessoAOutroProfessor() {
        givenOfferExists();
        User outroProfessor = user(11L, "outro");

        assertThrows(AccessDeniedException.class,
                () -> service.getOfferDetailsForApi(OFFER_ID, outroProfessor));

        verify(offerStudentRepository, never()).findByOffer(any());
    }

    @Test
    void buscaAlunosPorNomeIgnoraMaiusculasEMargens() {
        givenOfferExists();
        OfferStudent primeiro = enrollmentWithStudentName("João da Silva");
        OfferStudent segundo = enrollmentWithStudentName("Maria Souza");
        when(offerStudentRepository.findByOffer(offer)).thenReturn(List.of(primeiro, segundo));

        OfferStudentSummaryResponse response = mock(OfferStudentSummaryResponse.class);
        when(offerApiMapper.toOfferStudentSummary(primeiro)).thenReturn(response);

        assertThat(service.searchStudentsByNameForApi(OFFER_ID, professor, "  JOÃO  "))
                .containsExactly(response);
    }

    @Test
    void buscaAlunosComNomeNuloRetornaTodos() {
        givenOfferExists();
        when(offerStudentRepository.findByOffer(offer)).thenReturn(List.of(enrollment));

        OfferStudentSummaryResponse response = mock(OfferStudentSummaryResponse.class);
        when(offerApiMapper.toOfferStudentSummary(enrollment)).thenReturn(response);

        assertThat(service.searchStudentsByNameForApi(OFFER_ID, professor, null))
                .containsExactly(response);
    }

    @Test
    void buscaAlunosComNomeEmBrancoRetornaTodos() {
        givenOfferExists();
        when(offerStudentRepository.findByOffer(offer)).thenReturn(List.of(enrollment));

        OfferStudentSummaryResponse response = mock(OfferStudentSummaryResponse.class);
        when(offerApiMapper.toOfferStudentSummary(enrollment)).thenReturn(response);

        assertThat(service.searchStudentsByNameForApi(OFFER_ID, professor, "   "))
                .containsExactly(response);
    }

    @Test
    void buscaAlunosSemCorrespondenciaRetornaListaVazia() {
        givenOfferExists();
        when(offerStudentRepository.findByOffer(offer))
                .thenReturn(List.of(enrollmentWithStudentName("Maria Souza")));

        assertThat(service.searchStudentsByNameForApi(OFFER_ID, professor, "João")).isEmpty();
    }

    @Test
    void inscricaoDaOfertaDoProprioResponsavelERetornada() {
        givenEnrollmentExists();

        assertThat(service.getEnrollmentForResponsavel(OFFER_ID, STUDENT_ID, professor))
                .isSameAs(enrollment);
    }

    @Test
    void inscricaoInexistenteLancaExcecao() {
        when(offerStudentRepository.findByOffer_IdAndStudent_Id(OFFER_ID, STUDENT_ID))
                .thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.getEnrollmentForResponsavel(OFFER_ID, STUDENT_ID, professor));

        assertThat(exception.getMessage()).isEqualTo("Inscrição não encontrada.");
    }

    @Test
    void professorQueNaoEResponsavelDaOfertaTemAcessoNegado() {
        givenEnrollmentExists();
        User outroProfessor = user(11L, "outro");

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> service.getEnrollmentForResponsavel(OFFER_ID, STUDENT_ID, outroProfessor));

        assertThat(exception.getMessage())
                .isEqualTo("Você não é o professor responsável desta oferta.");
    }

    @Test
    void detalhesDaInscricaoNaApiUsamMapper() {
        givenEnrollmentExists();
        OfferStudentDetailsResponse response = mock(OfferStudentDetailsResponse.class);
        when(offerApiMapper.toOfferStudentDetails(enrollment)).thenReturn(response);

        assertThat(service.getEnrollmentDetailsForApi(OFFER_ID, STUDENT_ID, professor))
                .isSameAs(response);
    }

    @Test
    void obterPlanoDeTrabalhoRetornaPlanoEncontrado() {
        WorkPlan plan = new WorkPlan();
        when(workPlanRepository.findByOfferStudent(enrollment)).thenReturn(Optional.of(plan));

        assertThat(service.getWorkPlan(enrollment)).isSameAs(plan);
    }

    @Test
    void obterPlanoDeTrabalhoInexistenteLancaExcecao() {
        when(workPlanRepository.findByOfferStudent(enrollment)).thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.getWorkPlan(enrollment));

        assertThat(exception.getMessage()).isEqualTo("Plano de trabalho não encontrado.");
    }

    @Test
    void obterRelatorioRetornaRelatorioEncontrado() {
        Report report = new Report();
        when(reportRepository.findByOfferStudent(enrollment)).thenReturn(Optional.of(report));

        assertThat(service.getReport(enrollment)).isSameAs(report);
    }

    @Test
    void obterRelatorioInexistenteLancaExcecao() {
        when(reportRepository.findByOfferStudent(enrollment)).thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.getReport(enrollment));

        assertThat(exception.getMessage()).isEqualTo("Relatório não encontrado.");
    }

    @Test
    void historicoDeStatusVemDoRepositorioEmOrdemCronologica() {
        StatusChangeLog log = new StatusChangeLog();
        when(statusChangeLogRepository.findByOfferStudentOrderByChangedAtAsc(enrollment))
                .thenReturn(List.of(log));

        assertThat(service.getStatusLogs(enrollment)).containsExactly(log);
    }

    @Test
    void detalhesDoRelatorioNaApiUsamMapper() {
        givenEnrollmentExists();
        Report report = new Report();
        when(reportRepository.findByOfferStudent(enrollment)).thenReturn(Optional.of(report));
        ReportDetailsResponse response = mock(ReportDetailsResponse.class);
        when(offerApiMapper.toReportDetails(report)).thenReturn(response);

        assertThat(service.getReportDetailsForApi(OFFER_ID, STUDENT_ID, professor))
                .isSameAs(response);
    }

    @Test
    void concluirRelatorioAprovadoPeloSupervisorSalvaDadosEAtualizaStatus() {
        enrollment.setStatus(StudentOfferStatus.RELATORIO_APROVADO_SUPERVISOR);
        givenEnrollmentExists();
        Report report = new Report();
        when(reportRepository.findByOfferStudent(enrollment)).thenReturn(Optional.of(report));
        ConcludeReportFormDTO form = concludeReportForm("Relatório concluído.", 95);

        service.concludeReport(OFFER_ID, STUDENT_ID, professor, form);

        assertThat(report.getResponsavelParecer()).isEqualTo("Relatório concluído.");
        assertThat(report.getResponsavelFrequencia()).isEqualTo(95);
        assertThat(report.getResponsavelNota()).isEqualTo(form.getNota());
        assertThat(report.getResponsavelApprovedAt()).isNotNull();
        verify(reportRepository).save(report);
        assertThat(enrollment.getStatus()).isEqualTo(StudentOfferStatus.CONCLUIDO_RESPONSAVEL);
        verify(offerStudentRepository).save(enrollment);
        assertStatusLogged(StudentOfferStatus.RELATORIO_APROVADO_SUPERVISOR,
                StudentOfferStatus.CONCLUIDO_RESPONSAVEL,
                "Relatório concluído pelo professor responsável");
    }

    @ParameterizedTest
    @EnumSource(value = StudentOfferStatus.class,
            names = "RELATORIO_APROVADO_SUPERVISOR", mode = EnumSource.Mode.EXCLUDE)
    void concluirRelatorioComStatusInvalidoLancaExcecao(StudentOfferStatus status) {
        enrollment.setStatus(status);
        givenEnrollmentExists();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.concludeReport(OFFER_ID, STUDENT_ID, professor,
                        concludeReportForm("Parecer", 80)));

        assertThat(exception.getMessage())
                .isEqualTo("Ação indisponível: o status atual é \"" + status.getDisplayName() + "\".");
        assertThat(enrollment.getStatus()).isEqualTo(status);
        verify(reportRepository, never()).save(any());
        verify(statusChangeLogRepository, never()).save(any());
        verify(offerStudentRepository, never()).save(any());
    }

    @Test
    void concluirRelatorioSemRelatorioCadastradoNaoAlteraStatus() {
        enrollment.setStatus(StudentOfferStatus.RELATORIO_APROVADO_SUPERVISOR);
        givenEnrollmentExists();
        when(reportRepository.findByOfferStudent(enrollment)).thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.concludeReport(OFFER_ID, STUDENT_ID, professor,
                        concludeReportForm("Parecer", 80)));

        assertThat(exception.getMessage()).isEqualTo("Relatório não encontrado.");
        assertThat(enrollment.getStatus())
                .isEqualTo(StudentOfferStatus.RELATORIO_APROVADO_SUPERVISOR);
        verify(statusChangeLogRepository, never()).save(any());
    }

    @Test
    void concluirRelatorioPelaApiRetornaResumoDaInscricao() {
        enrollment.setStatus(StudentOfferStatus.RELATORIO_APROVADO_SUPERVISOR);
        givenEnrollmentExists();
        when(reportRepository.findByOfferStudent(enrollment)).thenReturn(Optional.of(new Report()));
        OfferStudentSummaryResponse response = mock(OfferStudentSummaryResponse.class);
        when(offerApiMapper.toOfferStudentSummary(enrollment)).thenReturn(response);

        OfferStudentSummaryResponse result = service.concludeReportForApi(
                OFFER_ID, STUDENT_ID, professor, concludeReportForm("Parecer", 90));

        assertThat(result).isSameAs(response);
        assertThat(enrollment.getStatus()).isEqualTo(StudentOfferStatus.CONCLUIDO_RESPONSAVEL);
    }

    @Test
    void obterDocumentacaoRetornaDocumentoEncontrado() {
        Documentation documentation = new Documentation();
        when(documentationRepository.findByOfferStudent(enrollment))
                .thenReturn(Optional.of(documentation));

        assertThat(service.getDocumentation(enrollment)).isSameAs(documentation);
    }

    @Test
    void obterDocumentacaoInexistenteLancaExcecao() {
        when(documentationRepository.findByOfferStudent(enrollment)).thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.getDocumentation(enrollment));

        assertThat(exception.getMessage()).isEqualTo("Documentação não encontrada.");
    }

    @Test
    void detalhesDaDocumentacaoNaApiUsamMapper() {
        givenEnrollmentExists();
        Documentation documentation = new Documentation();
        when(documentationRepository.findByOfferStudent(enrollment))
                .thenReturn(Optional.of(documentation));
        DocumentationDetailsResponse response = mock(DocumentationDetailsResponse.class);
        when(offerApiMapper.toDocumentationDetails(documentation)).thenReturn(response);

        assertThat(service.getDocumentationDetailsForApi(OFFER_ID, STUDENT_ID, professor))
                .isSameAs(response);
    }

    @Test
    void analisarDocumentacaoEnviadaSalvaDadosEAtualizaStatus() {
        enrollment.setStatus(StudentOfferStatus.DOCUMENTACAO_ENVIADA);
        givenEnrollmentExists();
        Documentation documentation = new Documentation();
        when(documentationRepository.findByOfferStudent(enrollment))
                .thenReturn(Optional.of(documentation));
        AnalyzeDocumentationFormDTO form = analyzeDocumentationForm("Documentação correta.", 100);

        service.analyzeDocumentation(OFFER_ID, STUDENT_ID, professor, form);

        assertThat(documentation.getResponsavelParecer()).isEqualTo("Documentação correta.");
        assertThat(documentation.getResponsavelFrequencia()).isEqualTo(100);
        assertThat(documentation.getResponsavelNota()).isEqualTo(form.getNota());
        assertThat(documentation.getResponsavelApprovedAt()).isNotNull();
        verify(documentationRepository).save(documentation);
        assertThat(enrollment.getStatus()).isEqualTo(StudentOfferStatus.CONCLUIDO_RESPONSAVEL);
        verify(offerStudentRepository).save(enrollment);
        assertStatusLogged(StudentOfferStatus.DOCUMENTACAO_ENVIADA,
                StudentOfferStatus.CONCLUIDO_RESPONSAVEL,
                "Documentação analisada pelo professor responsável");
    }

    @ParameterizedTest
    @EnumSource(value = StudentOfferStatus.class,
            names = "DOCUMENTACAO_ENVIADA", mode = EnumSource.Mode.EXCLUDE)
    void analisarDocumentacaoComStatusInvalidoLancaExcecao(StudentOfferStatus status) {
        enrollment.setStatus(status);
        givenEnrollmentExists();

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.analyzeDocumentation(OFFER_ID, STUDENT_ID, professor,
                        analyzeDocumentationForm("Parecer", 80)));

        assertThat(exception.getMessage())
                .isEqualTo("Ação indisponível: o status atual é \"" + status.getDisplayName() + "\".");
        assertThat(enrollment.getStatus()).isEqualTo(status);
        verify(documentationRepository, never()).save(any());
        verify(statusChangeLogRepository, never()).save(any());
        verify(offerStudentRepository, never()).save(any());
    }

    @Test
    void analisarDocumentacaoSemDocumentoCadastradoNaoAlteraStatus() {
        enrollment.setStatus(StudentOfferStatus.DOCUMENTACAO_ENVIADA);
        givenEnrollmentExists();
        when(documentationRepository.findByOfferStudent(enrollment)).thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.analyzeDocumentation(OFFER_ID, STUDENT_ID, professor,
                        analyzeDocumentationForm("Parecer", 80)));

        assertThat(exception.getMessage()).isEqualTo("Documentação não encontrada.");
        assertThat(enrollment.getStatus()).isEqualTo(StudentOfferStatus.DOCUMENTACAO_ENVIADA);
        verify(statusChangeLogRepository, never()).save(any());
    }

    @Test
    void analisarDocumentacaoPelaApiRetornaResumoDaInscricao() {
        enrollment.setStatus(StudentOfferStatus.DOCUMENTACAO_ENVIADA);
        givenEnrollmentExists();
        when(documentationRepository.findByOfferStudent(enrollment))
                .thenReturn(Optional.of(new Documentation()));
        OfferStudentSummaryResponse response = mock(OfferStudentSummaryResponse.class);
        when(offerApiMapper.toOfferStudentSummary(enrollment)).thenReturn(response);

        OfferStudentSummaryResponse result = service.analyzeDocumentationForApi(
                OFFER_ID, STUDENT_ID, professor, analyzeDocumentationForm("Parecer", 90));

        assertThat(result).isSameAs(response);
        assertThat(enrollment.getStatus()).isEqualTo(StudentOfferStatus.CONCLUIDO_RESPONSAVEL);
    }

    @Test
    void obterOfertaRetornaOfertaEncontrada() {
        givenOfferExists();

        assertThat(service.getOffer(OFFER_ID)).isSameAs(offer);
    }

    @Test
    void obterOfertaInexistenteLancaExcecao() {
        when(offerRepository.findById(OFFER_ID)).thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.getOffer(OFFER_ID));

        assertThat(exception.getMessage()).isEqualTo("Oferta não encontrada.");
    }

    @Test
    void resumoDeEncerramentoIndicaQuePodeEncerrarQuandoTodosAlunosEstaoConcluidos() {
        givenOfferExists();
        enrollment.setStatus(StudentOfferStatus.CONCLUIDO_RESPONSAVEL);
        when(offerStudentRepository.findByOffer(offer)).thenReturn(List.of(enrollment));
        ResponsibleCloseOfferSummaryResponse response =
                mock(ResponsibleCloseOfferSummaryResponse.class);
        when(offerApiMapper.toResponsibleCloseSummary(offer, List.of(enrollment), true))
                .thenReturn(response);

        assertThat(service.getCloseOfferSummaryForApi(OFFER_ID, professor)).isSameAs(response);
    }

    @Test
    void resumoDeEncerramentoIndicaQueNaoPodeEncerrarComAlunoPendente() {
        givenOfferExists();
        enrollment.setStatus(StudentOfferStatus.RELATORIO_ENVIADO);
        when(offerStudentRepository.findByOffer(offer)).thenReturn(List.of(enrollment));
        ResponsibleCloseOfferSummaryResponse response =
                mock(ResponsibleCloseOfferSummaryResponse.class);
        when(offerApiMapper.toResponsibleCloseSummary(offer, List.of(enrollment), false))
                .thenReturn(response);

        assertThat(service.getCloseOfferSummaryForApi(OFFER_ID, professor)).isSameAs(response);
    }

    @Test
    void encerrarOfertaSemAlunosPodeSerSolicitado() {
        givenOfferExists();
        when(offerStudentRepository.findByOffer(offer)).thenReturn(List.of());

        service.closeOffer(OFFER_ID, professor, "Nenhum aluno participou.");

        assertThat(offer.getStatus()).isEqualTo(OfferStatus.AGUARDANDO_ENCERRAMENTO_SECRETARIO);
        verify(offerRepository).save(offer);
    }

    @Test
    void encerrarOfertaPorOutroProfessorLancaExcecao() {
        givenOfferExists();
        User outroProfessor = user(11L, "outro");

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.closeOffer(OFFER_ID, outroProfessor, "Lições aprendidas."));

        assertThat(exception.getMessage()).isEqualTo("Você não é o responsável por esta oferta.");
        verify(offerRepository, never()).save(any());
        verify(offerStudentRepository, never()).findByOffer(any());
    }

    @Test
    void encerrarOfertaPelaApiRetornaResumoDaOferta() {
        givenOfferExists();
        when(offerStudentRepository.findByOffer(offer)).thenReturn(List.of());
        OfferSummaryResponse response = mock(OfferSummaryResponse.class);
        when(offerApiMapper.toOfferSummary(offer)).thenReturn(response);

        assertThat(service.closeOfferForApi(OFFER_ID, professor, "Lições aprendidas."))
                .isSameAs(response);
        assertThat(offer.getStatus()).isEqualTo(OfferStatus.AGUARDANDO_ENCERRAMENTO_SECRETARIO);
    }

    @Test
    void listarAlunosDaOfertaRetornaInscricoes() {
        givenOfferExists();
        when(offerStudentRepository.findByOffer(offer)).thenReturn(List.of(enrollment));

        assertThat(service.getOfferStudents(OFFER_ID)).containsExactly(enrollment);
    }

    private void givenEnrollmentExists() {
        when(offerStudentRepository.findByOffer_IdAndStudent_Id(OFFER_ID, STUDENT_ID))
                .thenReturn(Optional.of(enrollment));
    }

    private void givenOfferExists() {
        when(offerRepository.findById(OFFER_ID)).thenReturn(Optional.of(offer));
    }

    private void assertStatusLogged(
            StudentOfferStatus previous,
            StudentOfferStatus next,
            String description
    ) {
        ArgumentCaptor<StatusChangeLog> captor = ArgumentCaptor.forClass(StatusChangeLog.class);
        verify(statusChangeLogRepository).save(captor.capture());

        StatusChangeLog log = captor.getValue();
        assertThat(log.getOfferStudent()).isSameAs(enrollment);
        assertThat(log.getPreviousStatus()).isEqualTo(previous);
        assertThat(log.getNewStatus()).isEqualTo(next);
        assertThat(log.getDescription()).isEqualTo(description);
    }

    private OfferStudent enrollmentIn(Offer targetOffer) {
        OfferStudent result = new OfferStudent();
        result.setOffer(targetOffer);
        result.setStudent(user(STUDENT_ID, "aluno"));
        return result;
    }

    private OfferStudent enrollmentWithStudentName(String fullName) {
        OfferStudent result = new OfferStudent();
        result.setOffer(offer);
        User student = user(null, fullName);
        result.setStudent(student);
        return result;
    }

    private static ConcludeReportFormDTO concludeReportForm(String parecer, int frequencia) {
        ConcludeReportFormDTO form = new ConcludeReportFormDTO();
        form.setParecer(parecer);
        form.setFrequencia(frequencia);
        return form;
    }

    private static AnalyzeDocumentationFormDTO analyzeDocumentationForm(
            String parecer,
            int frequencia
    ) {
        AnalyzeDocumentationFormDTO form = new AnalyzeDocumentationFormDTO();
        form.setParecer(parecer);
        form.setFrequencia(frequencia);
        return form;
    }

    private static User user(Long id, String username) {
        User result = new User();
        result.setId(id);
        result.setUsername(username);
        result.setFullName(username);
        return result;
    }

    private static Offer offer(Long id, String semester) {
        Offer result = new Offer();
        result.setId(id);
        result.setSemester(semester);
        return result;
    }
}
